package tv.retwitch.mod;

public final class SvagaGradientSelfCheck {
    public static void main(String[] args) {
        SvagaGradient g = SvagaGradient.parse("linear-gradient(-45deg,#f00, #00ff0080, #00f 80%, #000)");
        assert g.angle == 315 && g.points.get(1).at == 4000;
        assert g.points.get(1).color == 0x8000ff00;
        String old = g.css();
        g.kind = "radial";
        assert g.css().startsWith("radial-gradient(circle, ");
        assert SvagaGradient.parse(g.css()).css().equals(g.css());
        g.kind = "linear";
        assert g.css().equals(old);
        SvagaGradient.Stop p = g.add();
        assert p.at == 2000;
        g.move(p,9500);
        assert g.points.indexOf(p) == 3;
        g.reverse();
        assert p.at == 500;
        g.distribute();
        assert p.at == 2500;
        g.repeat = true;
        assert SvagaGradient.parse(g.css()).css().equals(g.css());
        while (g.points.size()<SvagaGradient.LIMIT) g.add();
        assert g.add()==null && SvagaGradient.parse(g.css())!=null;
        assert SvagaGradient.parse("linear-gradient(to right,#fff,#000)") == null;
        assert SvagaGradient.parse("radial-gradient(circle,#fff 60%,#000 50%)") == null;
        assert SvagaGradient.parse("linear-gradient(90deg,#f00)") == null;
        assert SvagaGradient.parse("conic-gradient(from 28deg,#abc,#1234)").angle == 28;
        g = SvagaGradient.parse("linear-gradient(90deg,rgba(0, 0, 255, .5) 0%, rgb(10,20,30) 45%, rgba(255,0,0,1) 45%, #fafafa 87%)");
        assert g.points.size()==4 && g.points.get(0).color==0x800000ff;
        assert g.points.get(1).at==4500 && g.points.get(2).at==4500;
        assert g.points.get(2).color==0xffff0000 && g.points.get(1).color==0xff0a141e;
        assert SvagaGradient.parse(g.css()).css().equals(g.css());
        assert SvagaGradient.parse("radial-gradient(circle, rgba(256,0,1,1),#fff)") == null;
        System.out.println("SvagaGradientSelfCheck OK");
    }
}
