package tv.retwitch.mod;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Runs only inside the official Tribute frame. Telegram login and API credentials stay in WebView. */
final class TributeMiniApp {
    static final String TELEGRAM = "https://web.telegram.org";
    static final String OPEN = TELEGRAM + "/a/#?tgaddr=tg%3A%2F%2Fresolve%3Fdomain%3Dtribute%26appname%3Dapp";
    static final Set<String> ORIGINS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "https://app.tribute.tg", "https://app.g.tribute.tg", "https://web.tribute.tg")));

    // Tribute publishes content-hashed ES modules. Use its own activateGift action, with
    // no hardcoded build hash, manual authentication headers or arbitrary URLs from IRC.
    static final String SCRIPT =
            "(() => {\n" +
            " if (self === top || !location.ancestorOrigins || location.ancestorOrigins[0] !== '" + TELEGRAM + "') return;\n" +
            " const port = window.SvagaTribute;\n" +
            " const send = s => port.postMessage(s);\n" +
            " async function moduleText(url) {\n" +
            "   const r = await fetch(url,{mode:'same-origin',redirect:'error'});\n" +
            "   if (!r.ok) throw Error(); return r.text();\n" +
            " }\n" +
            " async function connect() {\n" +
            "   const main = Array.from(document.scripts, s => s.src).find(url => url.startsWith(location.origin + '/') &&\n" +
            "     /^\\/js\\/main\\.[\\w-]+\\.js$/.test(new URL(url).pathname));\n" +
            "   if (!main) throw Error(); const source = await moduleText(main);\n" +
            "   const files = [...new Set(source.match(/js\\/store\\.[\\w-]+\\.js/g) || [])].slice(0,8);\n" +
            "   const stores = await Promise.all(files.map(async file => {\n" +
            "     const url = location.origin + '/' + file;\n" +
            "     const code = await moduleText(url).catch(()=>'');\n" +
            "     if (!code.includes('activateGift(') || !code.includes('/follower/gift/subscriptions/')) return;\n" +
            "     return Object.values(await import(url)).find(s => typeof s?.activateGift === 'function');\n" +
            "   }));\n" +
            "   const api = stores.find(Boolean); if (!api) throw Error();\n" +
            "   let busy = false;\n" +
            "   port.onmessage = async ({data}) => {\n" +
            "     if (busy || !/^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/.test(data)) return;\n" +
            "     busy = true; let status = 'unknown';\n" +
            "     try {\n" +
            "       const result = await api.activateGift(data);\n" +
            "       if (result && typeof result === 'object' && !result.error && !result.code && result.success !== false) status = 'ok';\n" +
            "     } catch (e) {\n" +
            "       const http = e?.response?.status || e?.status;\n" +
            "       if (http === 401 || http === 403) status = 'login';\n" +
            "       else if (http === 429) status = 'limit';\n" +
            "       else if (e?.code === 'gift_already_activated') status = 'taken';\n" +
            "       else if (['gift_expired','gift_not_found','invalid_gift_code','gift_subscription_deleted','subscription_disabled'].includes(e?.code)) status = 'invalid';\n" +
            "     }\n" +
            "     busy = false; send(data + ':' + status);\n" +
            "   };\n" +
            "   send('ready');\n" +
            " }\n" +
            " addEventListener('load', () => connect().catch(() => send('unsupported')), {once:true});\n" +
            " addEventListener('pagehide', () => send('closed'));\n" +
            "})();";

    private TributeMiniApp() {}
}
