package tv.retwitch.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.proxy.mutableTypes.MutableField.Companion.toMutable
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.immutable.ImmutableField
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import java.io.File

private fun Method.vodStrings() = implementation?.instructions
    ?.mapNotNull { ((it as? ReferenceInstruction)?.reference as? StringReference)?.string }.orEmpty()

private fun BytecodePatchContext.mutableOf(method: Method): MutableMethod =
    mutableClassDefBy(method.definingClass).methods.first {
        it.name == method.name && it.returnType == method.returnType &&
            it.parameterTypes.map(Any::toString) == method.parameterTypes.map(Any::toString)
    }

private fun vodPart(label: String, block: () -> Unit) {
    try {
        block()
    } catch (e: Exception) {
        println("[ReTwitch] VOD player: $label skipped: $e")
    }
}

/** After `const vN, <literal>`: `vN = hook(vN)`. Range form, so any register works. */
private fun MutableMethod.filterLiteral(index: Int, hook: String) {
    val reg = (getInstruction(index) as OneRegisterInstruction).registerA
    addInstructions(
        index + 1,
        """
            invoke-static/range {v$reg .. v$reg}, $hook
            move-result v$reg
        """.trimIndent(),
    )
}

/**
 * VOD player options (31.8.0, each part skips on its own):
 *  - chat offset: the chat replay asks the comments fetcher (ChommentsFetcherImpl,
 *    31.8.0 `p67.m(int seconds, String playableId)`, the method naming
 *    "parseChommentResponse") for the comments at the player's second once a
 *    second; `VodChatSync.shift` moves that second by the VOD's own offset;
 *  - seek step: the overlay's seek buttons add -10 / +30 s per tap (touch
 *    listener, 31.8.0 `put.onTouch`), the media session -10000 / +30000 ms right
 *    before `SeekTrigger.BACK_BUTTON/FORWARD_BUTTON` (`rk90`); `VodSeek` swaps
 *    in the chosen steps (Twitch's label sums the same values);
 *  - autoplay: the "Up next" view (31.8.0 `ab2.w`, "Recommended model: ") stores
 *    its 10 s countdown subscription; `PlayerHook.onUpNextCountdown` cancels it.
 */
/**
 * Twitch's seek icons without their drawn-in 10 and 30, for `VodSeek.showStep`. The cast icons use the stock
 * ones, so these are copies. The arrow is the one path starting above the digits. Skipped softly: the
 * buttons keep the stock icons.
 */
private val seekIconsPatch = resourcePatch {
    execute {
        try {
            val res = get("res", false)
            val top = Regex("""pathData="M[\d.]+,([\d.]+)""")
            for ((stock, own) in listOf("ic_forward_30" to "rt_seek_forward", "ic_rewind_10" to "rt_seek_rewind")) {
                val icon = get("res/drawable/$stock.xml").readText()
                val paths = Regex("""<path\b[^>]*/>""").findAll(icon).map { it.value }.toList()
                val digits = paths.filter { top.find(it)!!.groupValues[1].toFloat() >= 5 }
                if (digits.size != paths.size - 1) throw PatchException("$stock: ${paths.size} paths, ${digits.size} digits")
                File(res, "drawable/$own.xml").writeText(digits.fold(icon) { text, path -> text.replace(path, "") })
            }
            println("[ReTwitch] seek icons without digits written")
        } catch (e: Exception) {
            println("[ReTwitch] seek icons skipped: $e")
        }
    }
}

val retwitchVodPlayerPatch = bytecodePatch(
    name = "ReTwitch VOD player",
    description = "Per-VOD chat offset, custom VOD seek steps and no autoplay of the next VOD/clip.",
) {
    compatibleWith(twitchCompatibility)

    dependsOn(retwitchExtensionPatch, seekIconsPatch)

    execute {
        val methods = ArrayList<Method>()
        classDefForEach { classDef -> methods += classDef.methods }

        vodPart("chat offset") {
            // 32.0.0 moved the parser's method reference out of the fetcher into a lambda's constructor.
            fun key(owner: String, name: String, params: List<*>) = "$owner->$name(${params.joinToString("")})"
            val parsers = methods.filter { "parseChommentResponse" in it.vodStrings() }
                .map { key(it.definingClass, it.name, it.parameterTypes) }.toSet()
            val fetch = methods.single { m ->
                m.parameterTypes.map(Any::toString) == listOf("I", "Ljava/lang/String;") && m.returnType != "V" &&
                    ("parseChommentResponse" in m.vodStrings() || m.implementation?.instructions?.any {
                        ((it as? ReferenceInstruction)?.reference as? MethodReference)
                            ?.let { ref -> key(ref.definingClass, ref.name, ref.parameterTypes) in parsers } == true
                    } == true)
            }
            // `.locals 18`: p0/p1 are above v15, hence the range form.
            mutableOf(fetch).addInstructions(
                0,
                """
                    invoke-static/range {p0 .. p1}, Ltv/retwitch/mod/VodChatSync;->shift(Ljava/lang/Object;I)I
                    move-result p1
                """.trimIndent(),
            )
        }

        vodPart("typed seek time") {
            val picker = "Landroid/widget/NumberPicker;"
            val dialog = "Ltv/twitch/android/shared/player/overlay/seekable/SeekToDialogFragment;"
            fun reads(method: Method): List<Int> {
                val code = method.implementation?.instructions?.toList().orEmpty()
                return code.indices.filter { i ->
                    val call = (code[i] as? ReferenceInstruction)?.reference as? MethodReference
                    val field = (code.getOrNull(i - 1) as? ReferenceInstruction)?.reference as? FieldReference
                    call?.definingClass == picker && call.name == "getValue" &&
                        code[i].opcode == Opcode.INVOKE_VIRTUAL &&
                        code.getOrNull(i - 1)?.opcode == Opcode.IGET_OBJECT &&
                        field?.definingClass == dialog && field.type == picker
                }
            }
            val target = mutableOf(methods.single { reads(it).size == 3 })
            // NumberPicker commits typed text on focus loss, but Twitch's Go button does not take focus.
            reads(target).sortedDescending().forEach { index ->
                val reg = (target.getInstruction(index) as FiveRegisterInstruction).registerC
                target.addInstructions(index, "invoke-virtual/range {v$reg .. v$reg}, $picker->clearFocus()V")
            }
            println("[ReTwitch] typed seek time: 3 pickers commit before Go")
        }

        vodPart("ongoing VOD start") {
            val vod = "Ltv/twitch/android/models/videos/VodModel;"
            fun ref(method: Method) = "${method.definingClass}->${method.name}(${method.parameterTypes.joinToString("")})${method.returnType}"
            fun callAt(method: Method, index: Int) =
                (method.implementation?.instructions?.elementAtOrNull(index) as? ReferenceInstruction)?.reference as? MethodReference
            fun same(a: MethodReference, b: Method) = a.definingClass == b.definingClass &&
                a.name == b.name && a.parameterTypes.map(Any::toString) == b.parameterTypes.map(Any::toString) && a.returnType == b.returnType
            // The full native mapper has both broadcast.id and owner.stream.id in its existing fragment.
            val mapper = methods.single { m ->
                m.returnType == vod && m.parameterTypes.size == 1 &&
                    m.implementation?.instructions?.any { ins ->
                        val c = (ins as? ReferenceInstruction)?.reference as? MethodReference
                        c?.definingClass == vod && c.name == "<init>" && c.parameterTypes.size > 20
                    } == true
            }
            val fragment = mutableClassDefBy(mapper.parameterTypes.single().toString())
            check(fragment.methods.any { "VodModelFragment(id=" in it.vodStrings() }) { "not a VOD model fragment" }
            val history = methods.single { m ->
                m.parameterTypes.map(Any::toString) == listOf(vod) && m.returnType == "Ljava/lang/Integer;" &&
                    m.implementation?.instructions?.any { ins ->
                        val c = (ins as? ReferenceInstruction)?.reference as? MethodReference
                        c?.definingClass == vod && c.name == "getViewingHistoryPositionSec"
                    } == true
            }
            // Only the initial no-timestamp branch: history, int/fallback, seconds->ms, boxed position, load.
            val sites = methods.flatMap { m ->
                val code = m.implementation?.instructions?.toList().orEmpty()
                code.indices.filter { i ->
                    val c = (code[i] as? ReferenceInstruction)?.reference as? MethodReference
                    c != null && same(c, history) && code.getOrNull(i + 1)?.opcode == Opcode.MOVE_RESULT_OBJECT &&
                        code.getOrNull(i + 2)?.opcode == Opcode.IF_EQZ &&
                        code.getOrNull(i + 7)?.opcode == Opcode.INT_TO_LONG &&
                        callAt(m, i + 8)?.let { it.definingClass == "Ljava/util/concurrent/TimeUnit;" && it.name == "toMillis" } == true &&
                        callAt(m, i + 11)?.let { it.definingClass == "Ljava/lang/Integer;" && it.name == "valueOf" } == true &&
                        callAt(m, i + 13)?.let { it.returnType == "V" && it.parameterTypes.size == 3 &&
                            it.parameterTypes[1].toString() == "Ljava/lang/String;" &&
                            it.parameterTypes[2].toString() == "Ljava/lang/Integer;" } == true
                }.map { m to it }
            }
            val (initial, index) = sites.single()
            val loadRef = callAt(initial, index + 13)!!
            val load = mutableClassDefBy(loadRef.definingClass).methods.single { m -> same(loadRef, m) }
            val owner = mutableClassDefBy(loadRef.definingClass)
            val modelField = owner.fields.single { it.type == vod }
            val loadCode = load.instructions.toList()
            val stores = loadCode.indices.filter { i -> loadCode[i].opcode == Opcode.IPUT &&
                loadCode.getOrNull(i - 1)?.opcode == Opcode.LONG_TO_INT &&
                ((loadCode[i] as? ReferenceInstruction)?.reference as? FieldReference)?.let {
                    it.type == "I" && it.definingClass != owner.type
                } == true &&
                ((loadCode.getOrNull(i + 1) as? ReferenceInstruction)?.reference as? FieldReference)?.type == vod }
            val store = stores.single()
            val positionStore = (loadCode[store] as ReferenceInstruction).reference as FieldReference
            val storeRegisters = loadCode[store] as TwoRegisterInstruction
            val positionReg = storeRegisters.registerA
            val receiverReg = load.implementation!!.registerCount - load.parameterTypes.size - 1
            check(receiverReg < 16 && positionReg < 16) { "initial position registers above v15" }
            check(loadCode.take(store).none { it.opcode.setsRegister() &&
                (it as? OneRegisterInstruction)?.registerA == receiverReg }) { "initial position receiver was overwritten" }
            val mutableMapper = mutableOf(mapper)
            val returns = mutableMapper.instructions.toList().indices.filter { mutableMapper.getInstruction(it).opcode == Opcode.RETURN_OBJECT }
            check(mutableMapper.implementation!!.registerCount - 2 > 1) { "no mapper scratch registers" }
            mutableClassDefBy(vod).instanceFields.add(ImmutableField(
                vod, "retwitchOngoingBroadcast", "Z", AccessFlags.PUBLIC.value, null, null, null,
            ).toMutable())
            returns.sortedDescending().forEach { i ->
                val result = (mutableMapper.getInstruction(i) as OneRegisterInstruction).registerA
                val temp = if (result == 0) 1 else 0
                check(result < 16) { "VOD mapper return above v15" }
                mutableMapper.addInstructions(i, """
                    move-object/from16 v$temp, p1
                    invoke-static {v$result, v$temp}, Ltv/retwitch/mod/VodStart;->noteModel(Ljava/lang/Object;Ljava/lang/Object;)V
                """.trimIndent())
            }
            val bridge = ImmutableMethod(owner.type, "retwitchVodStart",
                listOf(ImmutableMethodParameter("I", null, null)), "I",
                AccessFlags.PUBLIC.value or AccessFlags.SYNTHETIC.value, null, null, MutableMethodImplementation(3)).toMutable()
            bridge.addInstructions(0, """
                iget-object v0, p0, ${owner.type}->${modelField.name}:$vod
                invoke-static {v0, p1}, Ltv/retwitch/mod/VodStart;->initialMillis(Ljava/lang/Object;I)I
                move-result p1
                return p1
            """.trimIndent())
            owner.methods.add(bridge)
            // Replace the branch target itself: inserting before it would miss the explicit/resume branches.
            load.replaceInstruction(store, "invoke-virtual {v$receiverReg, v$positionReg}, ${owner.type}->retwitchVodStart(I)I")
            load.addInstructions(store + 1, """
                move-result v$positionReg
                iput v$positionReg, v${storeRegisters.registerB}, $positionStore
            """.trimIndent())
            println("[ReTwitch] ongoing VOD start: ${ref(mapper)}, ${owner.type}->${load.name}")
        }

        vodPart("manual ongoing VOD start") {
            val vod = "Ltv/twitch/android/models/videos/VodModel;"
            val presenter = methods.single { "Should not be called from VodPlayerPresenter" in it.vodStrings() }
            val owner = mutableClassDefBy(presenter.definingClass)
            val executor = owner.methods.single { method ->
                method.returnType == "V" && method.parameterTypes.size == 2 &&
                    method.parameterTypes[0].toString() == "I" && method.instructions.any { ins ->
                        val ref = (ins as? ReferenceInstruction)?.reference as? MethodReference
                        ins.opcode == Opcode.INVOKE_SUPER && ref?.returnType == "V" &&
                            ref.parameterTypes.map(Any::toString) == method.parameterTypes.map(Any::toString)
                    }
            }
            val trigger = executor.parameterTypes[1].toString()
            check(mutableClassDefBy(trigger).fields.map { it.name }.containsAll(listOf("SEEKBAR", "SEEK_MODAL", "UNSPECIFIED")))
            val model = owner.fields.single { it.type == vod }
            val bridge = ImmutableMethod(owner.type, "retwitchVodSeek",
                listOf(ImmutableMethodParameter("I", null, null), ImmutableMethodParameter(trigger, null, null)), "I",
                AccessFlags.PUBLIC.value or AccessFlags.SYNTHETIC.value, null, null, MutableMethodImplementation(4)).toMutable()
            bridge.addInstructions(0, """
                iget-object v0, p0, ${owner.type}->${model.name}:$vod
                invoke-static {v0, p1, p2}, Ltv/retwitch/mod/VodStart;->manualMillis(Ljava/lang/Object;ILjava/lang/Object;)I
                move-result p1
                return p1
            """.trimIndent())
            owner.methods.add(bridge)
            executor.addInstructions(0, """
                invoke-virtual/range {p0 .. p2}, ${owner.type}->retwitchVodSeek(I$trigger)I
                move-result p1
            """.trimIndent())
            println("[ReTwitch] manual ongoing VOD start: ${owner.type}->${executor.name}")
        }

        vodPart("seek buttons") {
            // `const vN, -10|30` right before `Integer.valueOf(vN)`: the per-tap seconds.
            fun sites(code: List<com.android.tools.smali.dexlib2.iface.instruction.Instruction>) = code.indices.filter { i ->
                val literal = (code[i] as? NarrowLiteralInstruction)?.narrowLiteral
                (literal == -10 || literal == 30) && code[i].opcode in setOf(Opcode.CONST_4, Opcode.CONST_16, Opcode.CONST) &&
                    ((code.getOrNull(i + 1) as? ReferenceInstruction)?.reference as? MethodReference)?.let {
                        it.definingClass == "Ljava/lang/Integer;" && it.name == "valueOf"
                    } == true
            }
            val touch = methods.single { m ->
                m.name == "onTouch" && m.parameterTypes.map(Any::toString) ==
                    listOf("Landroid/view/View;", "Landroid/view/MotionEvent;") &&
                    sites(m.implementation?.instructions?.toList().orEmpty()).size == 2
            }
            val target = mutableOf(touch)
            sites(target.instructions.toList()).sortedDescending().forEach {
                target.filterLiteral(it, "Ltv/retwitch/mod/VodSeek;->stepSeconds(I)I")
            }
        }

        vodPart("media session seek") {
            var patched = 0
            for (m in methods) {
                val code = m.implementation?.instructions?.toList() ?: continue
                val sites = code.indices.filter { i ->
                    val field = ((code.getOrNull(i + 1) as? ReferenceInstruction)?.reference as? FieldReference)
                        ?.takeIf { code[i + 1].opcode == Opcode.SGET_OBJECT && it.type == it.definingClass }
                    val literal = (code[i] as? NarrowLiteralInstruction)?.narrowLiteral
                    field != null && (field.name == "FORWARD_BUTTON" && literal == 30000 ||
                        field.name == "BACK_BUTTON" && literal == -10000)
                }
                if (sites.isEmpty()) continue
                val target = mutableOf(m)
                sites.sortedDescending().forEach { target.filterLiteral(it, "Ltv/retwitch/mod/VodSeek;->stepMillis(I)I") }
                patched += sites.size
            }
            if (patched == 0) throw PatchException("no SeekTrigger button literal found")
        }

        // The shade's seek buttons (31.9.0 fi70.r): new CustomAction("rewind" | "fast_forward", getString(...),
        // ic_rewind_10 | ic_forward_30, null). Their icons have 10 and 30 drawn in (reyohoho/ReTwitch-src#40).
        vodPart("notification seek icons") {
            var patched = 0
            for (m in methods) {
                val code = m.implementation?.instructions?.toList() ?: continue
                val sites = code.indices.filter { i ->
                    val ref = (code[i] as? ReferenceInstruction)?.reference as? MethodReference
                    code[i].opcode == Opcode.INVOKE_DIRECT && ref?.name == "<init>" &&
                        ref.definingClass == "Landroid/support/v4/media/session/PlaybackStateCompat\$CustomAction;" &&
                        ref.parameterTypes.map(Any::toString) ==
                        listOf("Ljava/lang/String;", "Ljava/lang/CharSequence;", "I", "Landroid/os/Bundle;") &&
                        (code[i] as FiveRegisterInstruction).let { call ->
                            fun lastWrite(reg: Int) = (i - 1 downTo 0).firstOrNull {
                                code[it].opcode.setsRegister() && (code[it] as? OneRegisterInstruction)?.registerA == reg
                            }
                            // Twitch's own two (Cast builds its actions with other ids); the label a String from getString.
                            val action = lastWrite(call.registerD)
                            val label = lastWrite(call.registerE)
                            action != null && code[action].opcode == Opcode.CONST_STRING &&
                                ((code[action] as ReferenceInstruction).reference as StringReference).string in
                                setOf("rewind", "fast_forward") &&
                                label != null && code[label].opcode == Opcode.MOVE_RESULT_OBJECT &&
                                ((code[label - 1] as? ReferenceInstruction)?.reference as? MethodReference)?.let {
                                    it.name == "getString" && it.returnType == "Ljava/lang/String;"
                                } == true
                        }
                }
                if (sites.isEmpty()) continue
                val target = mutableOf(m)
                sites.sortedDescending().forEach { i ->
                    val call = code[i] as FiveRegisterInstruction
                    target.addInstructions(
                        i,
                        """
                            invoke-static {v${call.registerD}, v${call.registerE}}, Ltv/retwitch/mod/VodSeek;->notificationLabel(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;
                            move-result-object v${call.registerE}
                            invoke-static {v${call.registerD}, v${call.registerF}}, Ltv/retwitch/mod/VodSeek;->notificationIcon(Ljava/lang/String;I)I
                            move-result v${call.registerF}
                        """.trimIndent(),
                    )
                }
                patched += sites.size
            }
            if (patched == 0) throw PatchException("no media session seek action")
        }

        vodPart("up next autoplay") {
            val render = methods.single { "Recommended model: " in it.vodStrings() }
            val target = mutableOf(render)
            val code = target.instructions.toList()
            // The countdown's Disposable is the only field this render method stores.
            val store = code.indices.single { i ->
                code[i].opcode == Opcode.IPUT_OBJECT &&
                    ((code[i] as ReferenceInstruction).reference as FieldReference).definingClass == render.definingClass
            }
            val insn = code[store] as TwoRegisterInstruction
            if (insn.registerA > 15 || insn.registerB > 15) throw PatchException("registers out of range")
            target.addInstructions(
                store + 1,
                "invoke-static {v${insn.registerB}, v${insn.registerA}}, " +
                    "Ltv/retwitch/mod/PlayerHook;->onUpNextCountdown(Ljava/lang/Object;Ljava/lang/Object;)V",
            )
        }
    }
}
