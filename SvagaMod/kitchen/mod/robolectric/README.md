# Android interaction checks

These are optional JUnit 4.13.2 tests using Robolectric 4.14.1 (API 35).
Run them separately from the JVM self-checks. Include the compiled, unrelocated
`mod/src` classes, the jars in `kitchen/libs`, and the Android checks in
`mod/test/tv` on the test classpath. Use an Android test module or a Robolectric
JUnit runner with the AndroidX Test monitor and Espresso idling-resource AAR
classes on the runtime classpath.

Run `tv.retwitch.mod.AndroidCheck` and `tv.retwitch.mod.Actions`. The latter
uses a fake Svaga+ session and a shadow of the HTTP API. The sign-in, vote, badge and
style tests operate on local fixtures only. There is no need to enter any
credentials.
