package tv.retwitch.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableField.Companion.toMutable
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.immutable.ImmutableField
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import org.w3c.dom.Element

private const val PREDICTION = "Ltv/twitch/android/shared/community/points/pub/models/PredictionEvent;"
private const val EVENT_DISPATCHER = "Ltv/twitch/android/core/mvp/viewdelegate/IEventDispatcher;"
private const val ALL_IN = "Ltv/retwitch/mod/PredictionAllIn;"

private val predictionAllInResources = resourcePatch {
    execute {
        for (two in listOf(true, false)) {
            val path = "res/layout/" + if (two) "two_option_prediction_layout.xml" else "prediction_option_detail_item.xml"
            try {
                val app = Regex("""(\w+):layout_constraintTop_toBottomOf""").find(get(path).readText())!!.groupValues[1]
                document(path).use { d ->
                    val all = d.getElementsByTagName("*")
                    fun view(id: String) = (0 until all.length).map { all.item(it) as Element }
                        .single { it.getAttribute("android:id") == "@id/$id" }
                    val native = view(if (two) "buttons_bottom_barrier" else "outcome_edit")
                    val parent = native.parentNode
                    val row = d.createElement("LinearLayout").apply {
                        setAttribute("android:id", "@+id/rt_prediction_all_in_row")
                        setAttribute("android:visibility", "gone")
                        setAttribute("android:orientation", "horizontal")
                        setAttribute("android:layout_width", "0dp")
                        setAttribute("android:layout_height", "wrap_content")
                        setAttribute("$app:layout_constraintStart_toStartOf", "parent")
                        setAttribute("$app:layout_constraintEnd_toEndOf", "parent")
                        setAttribute("$app:layout_constraintTop_toBottomOf", "@id/" + if (two) "buttons_bottom_barrier" else "outcome_edit")
                        if (!two) setAttribute("$app:layout_constraintBottom_toBottomOf", "parent")
                    }
                    for (suffix in if (two) listOf("_left", "_right") else listOf("")) {
                        row.appendChild(d.createElement("TextView").apply {
                            setAttribute("android:id", "@+id/rt_prediction_all_in$suffix")
                            setAttribute("android:visibility", "invisible")
                            setAttribute("android:layout_width", "0dp")
                            setAttribute("android:layout_height", "wrap_content")
                            setAttribute("android:minHeight", "48dp")
                            setAttribute("android:layout_weight", "1")
                            setAttribute("android:layout_margin", "4dp")
                            setAttribute("android:padding", "4dp")
                            setAttribute("android:gravity", "center")
                            setAttribute("android:textSize", "14sp")
                            setAttribute("android:maxLines", "2")
                            setAttribute("android:background", "@drawable/prediction_spend_background")
                            setAttribute("android:foreground", "@drawable/ripple_neutral")
                            setAttribute("android:textColor", "@color/prediction_button_icon_color")
                        })
                    }
                    if (two) view("prediction_detail_text").setAttribute("$app:layout_constraintTop_toBottomOf", "@id/rt_prediction_all_in_row")
                    else {
                        native.removeAttribute("$app:layout_constraintBottom_toBottomOf")
                        native.setAttribute("$app:layout_constraintBottom_toTopOf", "@id/rt_prediction_all_in_row")
                    }
                    parent.appendChild(row)
                }
            } catch (e: Exception) {
                println("[ReTwitch] prediction all-in layout $path skipped: $e")
            }
        }
    }
}

/** All R8 types and methods come from the native outcome binder, not from runtime name guesses. */
val retwitchPredictionAllInPatch = bytecodePatch(
    name = "ReTwitch prediction all-in",
    description = "Optionally adds a maximum prediction stake with an explicit confirmation.",
) {
    compatibleWith(twitchCompatibility)
    dependsOn(retwitchExtensionPatch, predictionAllInResources)
    execute {
        try {
            val classes = ArrayList<ClassDef>()
            classDefForEach { classes += it }
            val methods = classes.flatMap { it.methods }
            fun refs(m: Method) = m.implementation?.instructions?.mapNotNull {
                ((it as? ReferenceInstruction)?.reference as? MethodReference)
            }.orEmpty()
            val bind = methods.single { m ->
                val p = m.parameterTypes.map(Any::toString)
                m.returnType == "V" && p.size == 8 && p.take(4) == listOf("I", "Landroid/widget/TextView;", "Landroid/widget/ImageView;", "Landroid/widget/TextView;") &&
                    p[4] == "Ltv/twitch/android/shared/messageinput/pub/tray/Icon;" && p[7] == EVENT_DISPATCHER
            }
            val binder = mutableClassDefBy(bind.definingClass)
            val original = binder.methods.single { it.name == bind.name && it.parameterTypes == bind.parameterTypes }
            val casts = bind.implementation!!.instructions.mapNotNull {
                if (it.opcode == Opcode.CHECK_CAST) ((it as ReferenceInstruction).reference as TypeReference).type else null
            }.toSet()
            val castClasses = casts.mapNotNull { type -> classes.firstOrNull { it.type == type } }
            val state = mutableClassDefBy(castClasses.single { c -> c.methods.any { m ->
                m.name == "<init>" && m.parameterTypes.size == 3 && m.parameterTypes.take(2).map(Any::toString) == listOf("I", "Ljava/util/ArrayList;")
            } }.type)
            val ctor = state.methods.single { it.name == "<init>" && it.parameterTypes.size == 3 }
            val contributionType = ctor.parameterTypes[2].toString()
            val contributionClass = mutableClassDefBy(contributionType)
            val contributionCtor = contributionClass.methods.single { it.name == "<init>" }
            val amountReg = contributionCtor.implementation!!.registerCount - 1 // (this, outcome index, amount)
            val amountField = contributionCtor.instructions.single { it.opcode == Opcode.IPUT && (it as TwoRegisterInstruction).registerA == amountReg }
                .let { (it as ReferenceInstruction).reference as FieldReference }
            val amountGetter = contributionClass.methods.single { m -> m.returnType == "I" && m.name != "hashCode" && m.parameterTypes.isEmpty() &&
                m.implementation?.instructions?.any { ((it as? ReferenceInstruction)?.reference as? FieldReference)?.name == amountField.name } == true }
            val balance = refs(bind).first { it.definingClass == state.type && it.returnType == "I" }
            val contribution = refs(bind).firstOrNull { it.definingClass == state.type && it.returnType == contributionType }
                ?: state.methods.single { it.returnType == contributionType && it.parameterTypes.isEmpty() }.let {
                    com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference(state.type, it.name, emptyList(), contributionType)
                }
            val options = refs(bind).first { it.definingClass == state.type && it.returnType == "Ljava/util/List;" }
            val flag = castClasses.single { c -> c.methods.any { it.name == "<init>" && it.parameterTypes.map(Any::toString) == listOf("Z", "Z") } }
            val eligible = refs(bind).last { it.definingClass == flag.type && it.returnType == "Z" }
            val outcomeType = bind.parameterTypes[6].toString()
            val label = refs(bind).first { it.definingClass == outcomeType && it.returnType == "Ljava/lang/String;" }
            val color = refs(bind).first { it.definingClass == outcomeType && it.returnType == "I" }
            val event = methods.single { m -> m.name == "<init>" && m.parameterTypes.size == 3 &&
                m.parameterTypes.drop(1).map(Any::toString) == listOf("I", "Ljava/lang/Integer;") &&
                classes.any { c -> c.type == m.parameterTypes[0].toString() && c.fields.map { it.name }.containsAll(listOf("CUSTOM", "DEFAULT_PREDICTION")) } }
            val enumType = event.parameterTypes[0].toString()
            val dispatch = mutableClassDefBy(EVENT_DISPATCHER).methods.single { it.parameterTypes.map(Any::toString) == listOf("Ljava/lang/Object;") && it.returnType == "V" }
            val creations = methods.flatMap { m ->
                val code = m.implementation?.instructions?.toList().orEmpty()
                code.indices.filter { i -> (code[i] as? ReferenceInstruction)?.reference.let { r ->
                    r is MethodReference && r.definingClass == state.type && r.name == "<init>"
                } }.map { at ->
                    val source = (at - 1 downTo 0).first { i -> (code[i] as? ReferenceInstruction)?.reference.let { r ->
                        r is MethodReference && r.definingClass == PREDICTION && r.name == "getOutcomes"
                    } }
                    Triple(m, at, source)
                }
            }
            check(creations.size == 3) { "prediction state constructors: ${creations.size}" }
            state.instanceFields.add(ImmutableField(state.type, "retwitchPredictionId", "Ljava/lang/String;",
                AccessFlags.PUBLIC.value or AccessFlags.SYNTHETIC.value, null, null, null).toMutable())
            creations.forEach { (m, at, source) ->
                val target = mutableClassDefBy(m.definingClass).methods.single { it.name == m.name && it.parameterTypes == m.parameterTypes && it.returnType == m.returnType }
                val stateReg = (target.getInstruction<FiveRegisterInstruction>(at)).registerC
                val eventReg = (target.getInstruction<FiveRegisterInstruction>(source)).registerC
                check(stateReg < 16 && eventReg < 16) { "prediction id register above v15" }
                target.addInstructions(at + 1, "invoke-static {v$stateReg}, $ALL_IN->attachState(Ljava/lang/Object;)V")
                target.addInstructions(source, "invoke-static {v$eventReg}, $ALL_IN->noteEvent(Ljava/lang/Object;)V")
            }
            fun bridge(name: String, params: List<String>, registers: Int, static: Boolean = false) = ImmutableMethod(
                binder.type, name, params.map { ImmutableMethodParameter(it, null, null) }, "V",
                AccessFlags.PUBLIC.value or AccessFlags.SYNTHETIC.value or if (static) AccessFlags.STATIC.value else 0,
                null, null, MutableMethodImplementation(registers),
            ).toMutable()
            val send = bridge("retwitchAllIn", listOf("Ljava/lang/Object;", "I", "I"), 7)
            send.addInstructions(0, """
                new-instance v0, ${event.definingClass}
                sget-object v1, $enumType->CUSTOM:$enumType
                invoke-static {p3}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
                move-result-object v2
                invoke-direct {v0, v1, p2, v2}, ${event.definingClass}-><init>(${enumType}ILjava/lang/Integer;)V
                check-cast p1, $EVENT_DISPATCHER
                invoke-interface {p1, v0}, $EVENT_DISPATCHER->${dispatch.name}(Ljava/lang/Object;)V
                return-void
            """.trimIndent())
            binder.methods.add(send)
            val params = listOf(binder.type) + bind.parameterTypes.map(Any::toString)
            val wrapper = bridge("retwitchBindAllIn", params, 22, true) // 13 locals + 9 original arguments
            wrapper.addInstructionsWithLabels(0, """
                move-object/from16 v0, p2
                :rt_try
                const/4 v1, 0x0
                move/from16 v2, p1
                move-object/from16 v11, p7
                invoke-virtual {v11}, $label
                move-result-object v3
                const/4 v4, 0x0
                const/4 v5, 0x0
                const/4 v6, 0x0
                move-object/from16 v7, p8
                move-object/from16 v8, p0
                invoke-virtual {v11}, $color
                move-result v9
                move-object/from16 v10, p6
                instance-of v12, v10, ${state.type}
                if-eqz v12, :rt_render
                check-cast v10, ${state.type}
                iget-object v1, v10, ${state.type}->retwitchPredictionId:Ljava/lang/String;
                invoke-virtual {v10}, $balance
                move-result v4
                invoke-virtual {v10}, $contribution
                move-result-object v11
                if-eqz v11, :rt_options
                invoke-virtual {v11}, $contributionType->${amountGetter.name}()I
                move-result v5
                :rt_options
                invoke-virtual {v10}, $options
                move-result-object v11
                invoke-interface {v11, v2}, Ljava/util/List;->get(I)Ljava/lang/Object;
                move-result-object v11
                check-cast v11, ${flag.type}
                invoke-virtual {v11}, $eligible
                move-result v6
                :rt_render
                invoke-static/range {v0 .. v9}, $ALL_IN->bind(Landroid/widget/TextView;Ljava/lang/String;ILjava/lang/String;IIZLjava/lang/Object;Ljava/lang/Object;I)V
                :rt_end
                return-void
                :rt_failed
                move-exception v1
                invoke-static {v0, v1}, $ALL_IN->bindFailed(Landroid/widget/TextView;Ljava/lang/Throwable;)V
                return-void
            """.trimIndent())
            // Instruction insertion does not copy smali .catch directives into the method's exception table.
            wrapper.implementation!!.let { impl ->
                val handler = impl.instructions.indexOfFirst { it.opcode == Opcode.MOVE_EXCEPTION }
                impl.addCatch("Ljava/lang/Throwable;", impl.newLabelForIndex(1),
                    impl.newLabelForIndex(handler - 1), impl.newLabelForIndex(handler))
            }
            binder.methods.add(wrapper)
            original.addInstructions(0, "invoke-static/range {p0 .. p8}, ${binder.type}->retwitchBindAllIn(${params.joinToString("")})V")
            println("[ReTwitch] prediction all-in: ${state.type}, ${binder.type}->${bind.name}, 3 prediction-id sites")
        } catch (e: Exception) {
            println("[ReTwitch] prediction all-in skipped: $e")
        }
    }
}
