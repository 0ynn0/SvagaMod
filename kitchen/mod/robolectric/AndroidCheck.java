package tv.retwitch.mod;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import tv.retwitch.mod.emotes.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public class AndroidCheck {
 @Test public void authResponseKeepsTopLevelToken() throws Exception {
  org.json.JSONObject response=new org.json.JSONObject("{success:true,token:'Bearer fake',data:{is_linked:true}}");
  Assert.assertEquals("fake",SvagaSession.viewerToken(SvagaApi.payload("/api/auth/twitch/viewer",response)));
  Assert.assertSame(response,SvagaApi.payload("/api/viewer/me",response));
  Assert.assertSame(response.getJSONObject("data"),SvagaApi.payload("/api/viewer/channels",response));
  for (String invalid:new String[]{"", "Bearer ", "null", "Bearer Bearer fake","a\r\nb"}) {
   Assert.assertEquals("",SvagaSession.viewerToken(new org.json.JSONObject().put("token",invalid)));
  }
 }
 @Test public void spans() throws Exception { SvagaSpanSelfCheck.main(null); }
 @Test public void twitchEmotes() throws Exception { EmoteSpanSelfCheck.main(null); }
 @Test public void theatreRoutes() { RnTheatreHookSelfCheck.main(null); }
 @Test public void channels() throws Exception { ChannelTrackerSelfCheck.main(null); }
 @Test public void hub() throws Exception {
  android.app.Activity a=Robolectric.buildActivity(android.app.Activity.class).setup().get();
  SvagaHub.open(a);
  Assert.assertTrue(org.robolectric.shadows.ShadowDialog.getLatestDialog().isShowing());
 }
}
