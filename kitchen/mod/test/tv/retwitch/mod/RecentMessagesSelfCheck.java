package tv.retwitch.mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** JVM self-check for {@link RecentMessages#parse}; build/run like LiveRecordSelfCheck, main class tv.retwitch.mod.RecentMessagesSelfCheck. */
public final class RecentMessagesSelfCheck {

    public static void main(String[] args) {
        Object[] m = RecentMessages.parse("@badges=;display-name=Some\\sName;id=abc;room-id=1;tmi-sent-ts=1700000000000"
                + " :some!some@some.tmi.twitch.tv PRIVMSG #chan :hello :) there");
        assert m != null;
        Map<?, ?> tags = (Map<?, ?>) m[0];
        assert "Some Name".equals(tags.get("display-name")) : tags.get("display-name");
        assert "abc".equals(tags.get("id")) && "hello :) there".equals(m[1]) : m[1];
        assert RecentMessages.parse("@login=x;room-id=1 :tmi.twitch.tv CLEARCHAT #chan :x") == null;
        assert RecentMessages.parse(":tmi.twitch.tv PRIVMSG #chan :no tags") == null;
        assert RecentMessages.parse("@id=1 PRIVMSG #chan :no prefix") != null;
        assert "a;b\\c".equals(RecentMessages.unescape("a\\:b\\\\c"));
        checkBacklog();
        assert "d".equals(HistoryAnimation.findEndAnimation(Animator.class, new Holder()).getName());
        assert HistoryAnimation.findEndAnimation(Ambiguous.class, new Holder()) == null;
        assert HistoryAnimation.findEndAnimation(Animator.class, new Object()) == null;
        System.out.println("RecentMessagesSelfCheck OK");
    }

    private static void checkBacklog() {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < 205; i++) {
            lines.add("@historical=1;id=m" + i + " PRIVMSG #chan :same text");
        }
        lines.add("@id=notice NOTICE #chan :ignored");
        RecentMessages.Backlog history = new RecentMessages.Backlog(lines);
        assert history.lines.equals(lines.subList(5, 205));
        assert history.ids.size() == 200;
        assert history.ids.contains("m5") && history.ids.contains("m204");
        assert !history.ids.contains("m4") && !history.ids.contains("notice");
        assert !history.ids.contains("live");
        assert new RecentMessages.Backlog(null).lines.isEmpty();
    }

    // The host renames ItemAnimator and its methods. Never guess between two candidates.
    static class Holder {}
    abstract static class Animator {
        public final void c(Holder holder) {}
        public abstract void d(Holder holder);
        public abstract void e();
        public abstract boolean f();
    }
    abstract static class Ambiguous extends Animator {
        public abstract void g(Holder holder);
    }
}
