package tv.retwitch.mod;

import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;

public final class TributeGiftLinksSelfCheck {
    public static void main(String[] args) {
        if (args.length == 1 && "script".equals(args[0])) {
            System.out.print(TributeMiniApp.SCRIPT);
            return;
        }
        String a = "12345678-0000-0000-0000-0000000000ab";
        String b = "12345678-0000-0000-0000-0000000000cd";
        String base = "t.me/tribute/app?startapp=gift_";
        String first = "https://" + base + a;
        assert TributeGiftLinks.extract("Ловите ("+first+")! "+base+a+" ["+base+b+"]").equals(Arrays.asList(a,b));
        assert TributeGiftLinks.extract("«https://T.ME:443/Tribute/app/?x=1&amp;startapp=gift_"
                +a.toUpperCase(Locale.ROOT)+"»").equals(Collections.singletonList(a));
        for (String invalid : new String[]{null, "", "http://"+base+a, "evil."+base+a, "@"+base+a,
                "https://fake.example/"+base+a, "https://id@"+base+a, "https://"+base.replace("t.me","t.me:80")+a,
                first+"&startapp=gift_"+b, first+"&%73tartapp=gift_"+a, first+"foo",
                first.replace("tribute","tribute2"), first.replace("gift_","gift_sub_"), first+"%zz",
                first.replace("gift_","gift_../"), "https://evil.example/?url="+first}) {
            assert TributeGiftLinks.extract(invalid).isEmpty();
        }
        System.out.println("Tribute gift links OK");
    }
}
