package tv.retwitch.mod.emotes;

/** Only errors that another tunnel can fix warrant dropping the current host and retrying an emote image. */
public final class EmoteImageRetrySelfCheck {
    public static void main(String[] args) {
        assert EmoteHttp.retryImage(new java.net.SocketTimeoutException());
        assert EmoteHttp.retryImage(new java.net.SocketException("reset"));
        assert EmoteHttp.retryImage(new EmoteHttp.HttpError(502, "fixture"));
        assert !EmoteHttp.retryImage(new EmoteHttp.HttpError(404, "fixture"));
        assert !EmoteHttp.retryImage(new EmoteHttp.HttpError(429, "fixture"));
        assert !EmoteHttp.retryImage(new java.net.ProtocolException("too large"));
        System.out.println("EmoteImageRetrySelfCheck OK");
    }
}
