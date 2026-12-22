package tv.retwitch.mod;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.view.*;
import android.widget.*;
import android.webkit.WebView;
import android.net.Uri;
import android.app.*;
import org.json.*;
import java.util.concurrent.*;
import java.nio.file.Files;
import android.os.Looper;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE, shadows=Actions.MockApi.class,instrumentedPackages={"tv.retwitch.mod"})
public class Actions {
 @Implements(value=SvagaApi.class,isInAndroidSdk=false)
 public static class MockApi {
   static volatile String verb,path,ratingPath,ratingJson,voteJson;
   static volatile boolean withFont;
   static volatile int exchanges,profiles;
   static volatile String exchangeJson,profileJson;
   static volatile int exchangeStatus,profileStatus;
   static volatile JSONObject body;
   @Implementation public static JSONObject get(String p,String token)throws Exception{
    if(p.endsWith("/olesha/snapshot"))return new JSONObject("{viewers:{viewer:{name_gradient:'linear-gradient(90deg, #123456 0%, #abcdef 100%)',font_preset_id:3,name_effects:{glow_color:'#00ff00',glow_blur:4}}}}");
    if(p.startsWith("/api/auth/twitch/authorize-url?")) {
     String state=Uri.parse(p).getQueryParameter("state");
     return new JSONObject().put("url","https://id.twitch.tv/oauth2/authorize?client_id=n1hsangf078rhglie7k4vq93ccgedd"
       +"&redirect_uri=https%3A%2F%2Fsvagaplus.com%2Fviewer-connect&response_type=code&state="+state);
    }
    if(p.equals("/api/viewer/me")){
     assertEquals("fake",token);
     // Capture the reply before signalling the test that this request has started.
     int status=profileStatus;
     profiles++;
     if(status!=0)throw new SvagaApi.Error(status,new JSONObject("{message:'private'}"));
     return new JSONObject(profileJson);
    }
    if(withFont && p.endsWith("/font-presets"))return new JSONObject("{font_presets:[{id:3,name:'Test Mono',font_family:'Test Mono'},{id:13,name:'Test Serif',font_family:'Test Serif'}]}");
    if(p.contains("presets"))return new JSONObject("{presets:[{id:7,name:'test',css_value:'color:#ff0000'},"
      +"{id:8,name:'Own font',font_preset_id:13,css_value:'color:#123abc'},"
      +"{id:10,name:'CSS font',css_value:'color:#abcdef; font-family:Test Serif, Arial'}],font_presets:[]}");
    if (p.endsWith("/rating")) { ratingPath=p; return new JSONObject(ratingJson); }
    return new JSONObject("{swag_score:9,social_score:1}");
   }
   @Implementation public static JSONObject request(String v,String p,String token,JSONObject data,String[] tag)throws Exception{
    if(p.equals("/api/auth/twitch/viewer")){
     exchanges++;
     assertEquals("POST",v);
     assertNull(token);
     assertEquals("test",data.getString("twitch_code"));
     assertEquals("https://svagaplus.com/viewer-connect",data.getString("redirect_uri"));
     if(exchangeStatus!=0)throw new SvagaApi.Error(exchangeStatus,new JSONObject("{message:'private'}"));
     return new JSONObject(exchangeJson);
    }
    if(!"fake".equals(token))throw new AssertionError("Wrong credentials");
    if(p.contains("channels")&&p.endsWith("/rating")) { ratingPath=p; return new JSONObject(ratingJson); }
    if(p.endsWith("/color-slots")){
      assertEquals("GET",v);
      JSONObject slot=new JSONObject("{slot_index:6,kind:'gradient',name_effects:{stroke_color:'#000000',stroke_width:1,glow_color:'#04ff00',glow_blur:6}}").put("value",GRADIENT);
      return new JSONObject().put("slots",new JSONArray().put(slot));
    }
    if(withFont && p.endsWith("/channels"))return new JSONObject("{channels:[{channel_name:'olesha',current_color:{name_color:'#123456',font_preset_id:3}}]}");
    if(p.endsWith("/channels"))return new JSONObject("{channels:[{channel_name:'olesha',current_color:{name_color:'#123456'}}]}");
    if(p.endsWith("/subscriptions"))return new JSONObject("{subscriptions:[]}");
    if(p.endsWith("/collectible-badges"))return new JSONObject("{badges:[{id:'one',name:'First'}]}");
    verb=v;path=p;body=data;
    return new JSONObject(voteJson);
   }
 }
 Activity a;
 @Before public void setup() throws Exception {
   a=Robolectric.buildActivity(Activity.class).setup().get();
   AppContext.attach(a.getApplication());
   Files.write(a.getNoBackupFilesDir().toPath().resolve("svaga-session.json"),"{token:'fake',login:'myname',owner:''}".getBytes());
   MockApi.body=null;
   MockApi.ratingPath=null;
   MockApi.ratingJson="{swag_score:9,social_score:1,viewer:{twitch_id:'12'}}";
   MockApi.voteJson="{swag_score:10,social_score:2,next_vote_at:2000000000}";
   MockApi.withFont=false;
   MockApi.exchanges=MockApi.profiles=0;
   MockApi.exchangeStatus=MockApi.profileStatus=0;
   MockApi.exchangeJson="{success:true,token:'fake'}";
   MockApi.profileJson="{success:true,twitch_username:'myname'}";
 }
 static void waitFor(java.util.function.BooleanSupplier ready)throws Exception{
  for(int i=0;i<80;i++) {
   Shadows.shadowOf(Looper.getMainLooper()).idle();
   if(ready.getAsBoolean())return;
   Thread.sleep(25);
  }
  fail("timed out waiting for UI");
 }
 static TextView find(View v,String name){
   if(v instanceof TextView && name.equals(((TextView)v).getText().toString())) return (TextView)v;
   if(v instanceof ViewGroup){
    ViewGroup group=(ViewGroup)v;
    for(int i=0;i<group.getChildCount();i++){ TextView t=find(group.getChildAt(i),name);if(t!=null)return t; }
   }
   return null;
 }
 static void tap(View root,String text)throws Exception{
  waitFor(()->find(root,text)!=null);
  View v = find(root,text);
  while (!v.isClickable() && v.getParent() instanceof View) v = (View) v.getParent();
  assertTrue(v.performClick());
 }
 static WebView web(View v) {
   if(v instanceof WebView)return (WebView)v;
   if(v instanceof ViewGroup){
    ViewGroup group=(ViewGroup)v;
    for(int i=0;i<group.getChildCount();i++){ WebView t=web(group.getChildAt(i));if(t!=null)return t; }
   }
   return null;
 }
 static WebView browser()throws Exception{
   Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
   View root=dialog.getWindow().getDecorView();
   WebView view=web(root);
   assertNotNull(view);
   waitFor(()->view.getUrl()!=null);
   assertTrue(view.isAttachedToWindow());
   // A bare WebView in AlertDialog used to be measured with zero height.
   assertTrue(view.getMeasuredWidth()>0);
   assertTrue(view.getMeasuredHeight()>root.getMeasuredHeight()/2);
   assertEquals("id.twitch.tv",Uri.parse(view.getUrl()).getHost());
   return view;
 }
 @Test public void signInFromViewerCenter()throws Exception{
   SvagaSession.read().signOut();
   SvagaHub.open(a);
   View hub=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
   tap(hub,"Войти через Twitch");
   WebView view=browser();
   String state=Uri.parse(view.getUrl()).getQueryParameter("state");
   String login="https://www.twitch.tv/login";
   view.getWebViewClient().onPageStarted(view,login,null);
   view.getWebViewClient().onPageFinished(view,login);
   String redirect="https://svagaplus.com/viewer-connect?state="+state+"&code=test";
   view.getWebViewClient().onPageStarted(view,redirect,null);
   view.getWebViewClient().onPageFinished(view,redirect);
   waitFor(()->find(hub,"myname")!=null);
   assertEquals(1,MockApi.exchanges);
   assertEquals("myname",SvagaSession.read().login);
 }
 WebView returnFromTwitch()throws Exception{
   SvagaSession.read().signOut();
   SvagaSession.connect(a,()->{});
   WebView view=browser();
   String state=Uri.parse(view.getUrl()).getQueryParameter("state");
   String url="https://svagaplus.com/viewer-connect?state="+state+"&code=test";
   view.getWebViewClient().onPageStarted(view,url,null);
   view.getWebViewClient().onPageFinished(view,url);
   return view;
 }
 @Test public void wrappedProfileAndBearer()throws Exception{
   MockApi.exchangeJson="{success:true,token:'  Bearer fake  ',data:{telegram_linked:true}}";
   MockApi.profileJson="{success:true,data:{twitch_username:'  myname  '}}";
   returnFromTwitch();
   waitFor(()->SvagaSession.read()!=null);
   assertEquals("myname",SvagaSession.read().login);
   assertEquals("fake",SvagaSession.read().token);
   assertEquals(1,MockApi.profiles);
 }
 @Test public void loginFromExchangeAfterProfileConfirmation()throws Exception{
   MockApi.exchangeJson="{success:true,data:{token:'fake',twitch_login:'myname'}}";
   MockApi.profileJson="{success:true,is_linked:false}";
   returnFromTwitch();
   waitFor(()->SvagaSession.read()!=null);
   assertEquals("myname",SvagaSession.read().login);
   assertEquals(1,MockApi.profiles);
 }
 @Test public void separateWebsiteAndNoCodeReuse()throws Exception{
   MockApi.exchangeStatus=400;
   WebView view=returnFromTwitch();
   View root=view.getRootView();
   waitFor(()->find(root,"Обмен кода Twitch · HTTP 400")!=null);
   tap(root,"Открыть сайт Сваги+");
   Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
   WebView site=web(dialog.getWindow().getDecorView());
   waitFor(()->"https://svagaplus.com/viewer-connect".equals(site.getUrl()));
   site.getWebViewClient().onPageStarted(site,"https://svagaplus.com/viewer-connect?state=website&code=site-only",null);
   site.getWebViewClient().onPageFinished(site,"https://svagaplus.com/viewer/settings");
   assertNotNull(find(site.getRootView(),"Сайт Сваги+ · Отдельный вход для сайта"));
   assertNull(SvagaSession.read());
   assertEquals(1,MockApi.exchanges);
   assertEquals(0,MockApi.profiles);
 }
 @Test public void rejectedSessionNeverSaved()throws Exception{
   MockApi.exchangeJson="{success:true,token:'fake',twitch_login:'myname'}";
   MockApi.profileStatus=401;
   View root=returnFromTwitch().getRootView();
   waitFor(()->find(root,"Профиль Сваги+ · HTTP 401")!=null);
   assertNull(SvagaSession.read());
   assertEquals(1,MockApi.profiles);
   assertEquals(1,MockApi.exchanges);
 }
 @Test public void retryProfileOnly()throws Exception{
   MockApi.profileStatus=503;
   returnFromTwitch();
   waitFor(()->MockApi.profiles==1);
   MockApi.profileStatus=0;
   for(int i=0;i<80&&SvagaSession.read()==null;i++){
     Shadows.shadowOf(Looper.getMainLooper()).idleFor(200,TimeUnit.MILLISECONDS);
     Thread.sleep(25);
   }
   assertNotNull(SvagaSession.read());
   assertEquals(2,MockApi.profiles);
   assertEquals(1,MockApi.exchanges);
 }
 @Test public void invalidStateAndRetry()throws Exception{
   SvagaSession.read().signOut();
   SvagaSession.connect(a,()->fail("Unexpected sign-in"));
   WebView view=browser();
   String url=view.getUrl();
   view.getWebViewClient().onPageStarted(view,"https://svagaplus.com/viewer-connect?state=wrong&code=test",null);
   assertNotNull(find(view.getRootView(),"Вход отменён или не подтверждён"));
   tap(view.getRootView(),"Повторить");
   WebView next=browser();
   assertNotEquals(url,next.getUrl());
   next.getWebViewClient().onPageStarted(next,next.getUrl().replace("id.twitch.tv","id.twitch.tv.example.org"),null);
   assertNotNull(find(next.getRootView(),"Не удалось подтвердить адрес страницы входа."));
   assertNull(SvagaSession.read());
   assertEquals(0,MockApi.exchanges);
 }
 @Test public void loginTimeout()throws Exception{
   SvagaSession.read().signOut();
   SvagaSession.connect(a,()->fail("Unexpected sign-in"));
   WebView view=browser();
   Shadows.shadowOf(Looper.getMainLooper()).idleFor(31,TimeUnit.SECONDS);
   assertNotNull(find(view.getRootView(),"Время ожидания истекло. Проверьте подключение и повторите вход."));
   tap(view.getRootView(),"Отмена");
   assertNull(SvagaSession.read());
 }
 @Test public void vote()throws Exception{
   SvagaRating rating=new SvagaRating(a,"12","Target",0xffefeff1);
   a.setContentView(rating);
   rating.load();
   waitFor(()->find(rating,"+").isShown());
   assertEquals("/api/v3/social/channels/olesha/viewers/target/rating",MockApi.ratingPath);
   assertTrue(find(rating,"9").isShown());
   assertTrue(find(rating,"+1").isShown());
   tap(rating,"+");
   waitFor(()->MockApi.body!=null);
   assertEquals("POST",MockApi.verb);
   assertEquals("/api/v3/social/channels/olesha/votes",MockApi.path);
   assertEquals(1,MockApi.body.getInt("value"));
   assertEquals("target",MockApi.body.getString("target_login"));
   waitFor(()->find(rating,"+2")!=null);
   assertTrue(find(rating,"10").isShown());
   assertFalse(find(rating,"+").isEnabled());
   assertFalse(find(rating,"−").isEnabled());
 }
 @Test public void viewerScoresAboveVotesInBothThemes()throws Exception{
   for(boolean dark:new boolean[]{true,false}){
     SvagaRating rating=new SvagaRating(a,"12","Target",dark?0xffefeff1:0xff0e0e10);
     MockApi.ratingJson="{swag_score:0,social_score:-12}";
     a.setContentView(rating);
     rating.load();
     waitFor(()->find(rating,"−").isShown());
     int width=Math.round(320*a.getResources().getDisplayMetrics().density);
     rating.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
     rating.layout(0,0,width,rating.getMeasuredHeight());
     TextView plus=find(rating,"+"), minus=find(rating,"−");
     assertEquals(plus.getWidth(),minus.getWidth());
     assertTrue(plus.getHeight()>=Math.round(48*a.getResources().getDisplayMetrics().density));
     assertTrue(plus.getBackground() instanceof android.graphics.drawable.RippleDrawable);
     assertTrue(minus.getBackground() instanceof android.graphics.drawable.RippleDrawable);
     android.graphics.Rect button=new android.graphics.Rect();
     minus.getDrawingRect(button);
     rating.offsetDescendantRectToMyCoords(minus,button);
     for(String text:new String[]{"Свага","Соцрейтинг","0","-12","−","+"}){
       TextView v=find(rating,text);
       assertTrue(text,v.isShown());
       assertEquals(text,dark,android.graphics.Color.luminance(v.getCurrentTextColor())>0.3f);
       if(v==plus||v==minus)continue;
       android.graphics.Rect box=new android.graphics.Rect();
       v.getDrawingRect(box);
       rating.offsetDescendantRectToMyCoords(v,box);
       assertTrue(text,box.height()>0 && box.bottom<=button.top);
     }
   }
 }
 @Test public void voteDownReloadsPartialResponse()throws Exception{
   SvagaRating rating=new SvagaRating(a,"12","Target",0xffefeff1);
   a.setContentView(rating);
   rating.load();
   waitFor(()->find(rating,"−").isShown());
   MockApi.voteJson="{social_score:-1}";
   MockApi.ratingJson="{score:12345,social_score:-1}";
   tap(rating,"−");
   waitFor(()->find(rating,"-1")!=null);
   assertEquals(-1,MockApi.body.getInt("value"));
   assertTrue(find(rating,"12 345").isShown());
 }
 @Test public void guestAndOwnCardShowScoresWithoutVoting()throws Exception{
   for(String login:new String[]{"MYNAME","Target"}){
     boolean guest="Target".equals(login);
     if(guest) SvagaSession.read().signOut();
     SvagaRating rating=new SvagaRating(a,"12",login,0xffefeff1);
     a.setContentView(rating);
     rating.load();
     waitFor(()->find(rating,"+1")!=null);
     assertTrue(find(rating,"9").isShown());
     assertFalse(find(rating,"−").isShown());
     assertFalse(find(rating,"+").isShown());
     assertEquals(guest,find(rating,"Войти в Свагу+").isShown());
   }
 }
 @Test public void copyBeforeSaving()throws Exception{
   MockApi.withFont=true;
   SvagaHub.copy(a,"","Viewer");
   View root=latest();
   waitFor(()->find(root,"Настроить градиент")!=null);
   assertNull(MockApi.body);
   tap(root,"Сохранить на канале Olesha");
   waitFor(()->MockApi.body!=null);
   assertEquals(3,MockApi.body.getInt("font_preset_id"));
   assertEquals(4,MockApi.body.getJSONObject("name_effects").getInt("glow_blur"));
   assertTrue(MockApi.body.getString("name_gradient").contains("#abcdef"));
 }
 @Test public void randomizeOnlyDraft()throws Exception{
   SvagaHub.open(a);
   View root=latest();
   tap(root,"Оформление ника");
   tap(root,"Случайный стиль");
   tap(root,"Случайный стиль");
   assertNull(MockApi.body);
   assertNotNull(find(root,"Настроить градиент"));
   tap(root,"Сохранить на канале Olesha");
   waitFor(()->MockApi.body!=null);
   SvagaGradient g=SvagaGradient.parse(MockApi.body.getString("name_gradient"));
   assertNotNull(g);
   assertTrue(g.points.size()>=2 && g.points.size()<=5);
 }
 @Test public void statsRollOverAndReset() throws Exception {
   android.content.SharedPreferences prefs=a.getSharedPreferences("svaga_watch_time",0);
   PersonalStats.add(prefs,"first",60000,1);
   PersonalStats.add(prefs,"second",120000,2);
   assertEquals(180000,prefs.getLong("total",0));
   assertEquals(120000,prefs.getLong("today",0));
   SettingsScreen.show(a,"Личная статистика",PersonalStats::show,false,null);
   assertNotNull(find(latest(),"first"));
   tap(latest(),"Очистить статистику");
   org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
   Shadows.shadowOf(Looper.getMainLooper()).idle();
   assertEquals(0,prefs.getLong("total",0));
 }
 @Test public void style()throws Exception{
   SvagaHub.open(a);
   View root=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
   tap(root,"Оформление ника");
   tap(root,"Сохранить на канале Olesha");
   waitFor(()->MockApi.body!=null);
   assertEquals("PUT",MockApi.verb);
   assertEquals("/api/viewer/channel/olesha/color",MockApi.path);
   assertEquals("#123456", MockApi.body.getString("name_color"));
 }
 @Test public void badge() throws Exception{
   SvagaHub.open(a);
   View root=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
   tap(root,"Коллекционные значки");
   tap(root,"First");
   waitFor(()->MockApi.body!=null);
   assertEquals("PUT",MockApi.verb);
   assertEquals("/api/viewer/collectible-badge-selection",MockApi.path);
   assertEquals("one",MockApi.body.getString("badge_id"));
 }
 static void touch(Dialog dialog,View rail,int action,float fraction) {
   int[] xy=new int[2];
   rail.getLocationInWindow(xy);
   float edge=16*rail.getResources().getDisplayMetrics().density;
   float x=xy[0]+edge+fraction*(rail.getWidth()-2*edge);
   MotionEvent event=MotionEvent.obtain(0,android.os.SystemClock.uptimeMillis(),action,x,xy[1]+rail.getHeight()/2f,0);
   try { dialog.dispatchTouchEvent(event); } finally { event.recycle(); }
 }
 @Config(qualifiers="w390dp-h845dp-xhdpi")
 @Test public void gradientTouchThroughDialog() throws Exception {
   SvagaHub.open(a);
   View root=latest();
   tap(root,"Оформление ника");
   tap(root,"Конструктор градиента");
   Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
   View page=latest();
   Shadows.shadowOf(Looper.getMainLooper()).idleFor(500,TimeUnit.MILLISECONDS);
   View rail=described(page,"Шкала градиента");
   assertTrue(rail.isAttachedToWindow() && rail.getWidth()>0);
   touch(dialog,rail,MotionEvent.ACTION_DOWN,1);
   touch(dialog,rail,MotionEvent.ACTION_MOVE,.996f);
   touch(dialog,rail,MotionEvent.ACTION_UP,.996f);
   Shadows.shadowOf(Looper.getMainLooper()).idleFor(100,TimeUnit.MILLISECONDS);
   assertNotNull(find(page,"Точка 2 из 2"));
   assertSame(rail,described(page,"Шкала градиента"));
   assertNotNull(find(page,"#00c8ff"));
   SeekBar position=(SeekBar)described(page,"Позиция");
   assertEquals(10000,position.getProgress());
   touch(dialog,rail,MotionEvent.ACTION_DOWN,.5f);
   touch(dialog,rail,MotionEvent.ACTION_CANCEL,.5f);
   assertNotNull(find(page,"Точка 2 из 2"));
   assertEquals(10000,position.getProgress());
   touch(dialog,rail,MotionEvent.ACTION_DOWN,.5f);
   touch(dialog,rail,MotionEvent.ACTION_UP,.5f);
   assertNotNull(find(page,"Точка 2 из 3"));
   assertTrue(described(page,"Удалить точку").isShown());
   assertEquals(5000,position.getProgress());
   touch(dialog,rail,MotionEvent.ACTION_DOWN,.5f);
   touch(dialog,rail,MotionEvent.ACTION_MOVE,.7f);
   assertEquals(7000,position.getProgress());
   touch(dialog,rail,MotionEvent.ACTION_CANCEL,.7f);
   assertEquals(5000,position.getProgress());
   touch(dialog,rail,MotionEvent.ACTION_DOWN,.5f);
   touch(dialog,rail,MotionEvent.ACTION_MOVE,.3f);
   touch(dialog,rail,MotionEvent.ACTION_UP,.3f);
   assertEquals(3000,position.getProgress());
   touch(dialog,rail,MotionEvent.ACTION_DOWN,0);
   touch(dialog,rail,MotionEvent.ACTION_UP,0);
   assertNotNull(find(page,"Точка 1 из 3"));
   assertEquals(0,position.getProgress());
   assertNotNull(find(page,"#9146ff"));
   assertNull(MockApi.body);
 }
 @Test public void gradientDraft() throws Exception {
   SvagaHub.open(a);
   Dialog screen=org.robolectric.shadows.ShadowDialog.getLatestDialog();
   View root=screen.getWindow().getDecorView();
   tap(root,"Оформление ника");
   tap(root,"Цвет или пресет");
   AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
   ListView list=dialog.getListView();
   assertEquals("Градиент",list.getItemAtPosition(2));
   list.performItemClick(null,2,2);
   tap(root,"Настроить градиент");
   Dialog picker=org.robolectric.shadows.ShadowDialog.getLatestDialog();
   assertNotSame(screen,picker);
   View page=picker.getWindow().getDecorView();
   tap(page,"+ Добавить точку");
   tap(page,"Цвет точки");
   AlertDialog color=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
   ((EditText)find(color.getWindow().getDecorView(),"#4887ff")).setText("#ffbb00");
   color.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
   waitFor(()->find(page,"#ffbb00")!=null);
   tap(page,"Позиция");
   AlertDialog position=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
   ((EditText)find(position.getWindow().getDecorView(),"50")).setText("63");
   position.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
   waitFor(()->find(page,"63%")!=null);
   tap(page,"Угол");
   AlertDialog exact=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
   ((EditText)find(exact.getWindow().getDecorView(),"90")).setText("137");
   exact.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
   waitFor(()->find(page,"137°")!=null);
   tap(page,"Радиальный");
   assertNull(find(page,"Угол"));
   assertNotNull(find(page,"Точка 2 из 3"));
   tap(page,"Линейный");
   assertNotNull(find(page,"137°"));
   tap(page,"Радиальный");
   tap(page,"Применить градиент");
   assertNull(MockApi.body);
   tap(root,"Сохранить на канале Olesha");
   waitFor(()->MockApi.body!=null);
   assertEquals("radial-gradient(circle, #9146ff 0%, #ffbb00 63%, #00c8ff 100%)",MockApi.body.getString("name_gradient"));
   assertFalse(MockApi.body.has("name_color"));
 }
 @Implements(value=tv.retwitch.mod.ads.VaftLog.class,isInAndroidSdk=false)
 public static class LogDownloads {
   static final java.util.Map<String,java.io.ByteArrayOutputStream> files=new java.util.HashMap<>();
   @Implementation public static java.io.OutputStream openDownload(android.content.Context c,String name) {
     java.io.ByteArrayOutputStream stream=new java.io.ByteArrayOutputStream();
     files.put(name,stream);
     return stream;
   }
 }
 @Config(shadows=LogDownloads.class)
 @Test public void svagaLogFilesAndHeaders() throws Exception {
   String vaft=tv.retwitch.mod.ads.VaftLog.setEnabled(a,true);
   assertNotNull(vaft);
   assertEquals(vaft,tv.retwitch.mod.ads.VaftLog.setEnabled(a,false));
   String ui=UiStallLog.setEnabled(a,true);
   assertNotNull(ui);
   assertEquals(ui,UiStallLog.setEnabled(a,false));
   String bans=BanDiag.setEnabled(a,true);
   assertNotNull(bans);
   assertEquals(bans,BanDiag.setEnabled(a,false));
   String[] names={vaft,ui,bans}, kinds={"vaft","ui","bans"};
   for (int i=0;i<names.length;i++) {
     assertTrue(names[i],names[i].matches("SvagaMod-"+kinds[i]+"-\\d{4}-\\d{2}-\\d{2}-\\d{6}\\.txt"));
     java.io.ByteArrayOutputStream file=LogDownloads.files.get(names[i]);
     waitFor(()->file.size()>0);
     assertTrue(file.toString("UTF-8").contains("log started: SvagaMod "+BuildInfo.VERSION_NAME));
   }
 }
 @Test public void svagaBackupAndLegacyImport() throws Exception {
   SettingsBackup.exportTo(a);
   android.content.Intent intent=Shadows.shadowOf(a).getNextStartedActivity();
   assertNotNull(intent);
   assertEquals(android.content.Intent.ACTION_CREATE_DOCUMENT,intent.getAction());
   assertTrue(intent.getStringExtra(android.content.Intent.EXTRA_TITLE)
       .matches("SvagaMod-settings-\\d{4}(-\\d{2}){5}\\.json"));
   String legacy="{format:'retwitch-settings',version:1,prefs:{retwitch_sample:{size:['i',42]}}}";
   assertTrue(SettingsBackup.restore(a,legacy)>0);
   android.content.SharedPreferences prefs=a.getSharedPreferences("retwitch_sample",0);
   assertEquals(42,prefs.getInt("size",0));
   JSONObject backup=SettingsBackup.snapshot(a);
   assertEquals("SvagaMod",backup.getString("app"));
   assertEquals("retwitch-settings",backup.getString("format"));
   assertEquals(BuildInfo.VERSION_NAME,backup.getString("mod"));
   prefs.edit().remove("size").commit();
   assertTrue(SettingsBackup.restore(a,backup.toString())>0);
   assertEquals(42,prefs.getInt("size",0));
   assertEquals(-1,SettingsBackup.restore(a,"{format:'other',prefs:{}}"));
   assertEquals(42,prefs.getInt("size",0));
   assertTrue(Strings.backupNotOurs().contains("SvagaMod"));
 }
 @Config(qualifiers="ru")
 @Test public void localTestReportUsesSvagaMod() throws Exception {
   SettingsHook.showMainMenu(a);
   tap(latest(),"Диагностика");
   tap(latest(),Strings.menuTestCrash());
   AlertDialog dialog=alert();
   assertTrue(Strings.testCrashMessage().contains("SvagaMod"));
   try {
     dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
     org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
     fail("Expected the local test exception");
   } catch (RuntimeException e) {
     assertTrue(e.getMessage().startsWith("SvagaMod TestCrash"));
     assertTrue(e.getMessage().contains(BuildInfo.VERSION_NAME));
   }
 }
 @Config(qualifiers="ru")
 @Test public void mainMenuWithoutSupportLinks() throws Exception {
   SettingsHook.showMainMenu(a);
   View root=latest();
   waitFor(()->find(root,"Свага+")!=null);
   assertNotNull(find(root,"Быстрая настройка"));
   assertNotNull(find(root,"Скрыть элементы"));
   assertNotNull(find(root,"Просмотр"));
   for(String label:new String[]{"Новости / поддержать разработку","Telegram","Boosty","Сайт","GitHub"})
     assertNull(label,find(root,label));
 }
 @Config(qualifiers="ru")
 @Test public void ideasAndBugsOpensIssueTemplateChooser() throws Exception {
   SettingsHook.showMainMenu(a);
   View root=latest();
   assertNotNull(find(root,"Сервис"));
   tap(root,"Идеи и баги");
   android.content.Intent intent=Shadows.shadowOf(a).getNextStartedActivity();
   assertNotNull(intent);
   assertEquals(android.content.Intent.ACTION_VIEW,intent.getAction());
   assertEquals("https://github.com/0ynn0/SvagaMod/issues/new/choose",intent.getDataString());
 }
 @Test public void profileNavigation() throws Exception {
   SvagaHub.open(a);
   Dialog screen=org.robolectric.shadows.ShadowDialog.getLatestDialog();
   View root=screen.getWindow().getDecorView();
   waitFor(()->find(root,"Соцрейтинг")!=null);
   boolean initial=ChatSettings.svagaNames();
   tap(root,"Стили ников");
   assertEquals(!initial,ChatSettings.svagaNames());
   tap(root,"Подписки");
   waitFor(()->find(root,"Пока нет подписок")!=null);
   screen.onBackPressed();
   tap(root,"Стили ников");
   assertEquals(initial,ChatSettings.svagaNames());
   assertTrue(screen.isShowing());
 }
 static View latest() {
   return org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
 }
 static AlertDialog alert() { return org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog(); }
 static View described(View v,String label) {
   if(label.equals(v.getContentDescription())) return v;
   if(v instanceof ViewGroup){
     ViewGroup g=(ViewGroup)v;
     for(int i=0;i<g.getChildCount();i++){
       View child=described(g.getChildAt(i),label);
       if(child!=null)return child;
     }
   }
   return null;
 }
 static Object span(TextView text) {
   if(text==null || !(text.getText() instanceof android.text.Spanned))return null;
   android.text.Spanned value=(android.text.Spanned)text.getText();
   Object[] spans=value.getSpans(0,value.length(),android.text.style.ReplacementSpan.class);
   return spans.length==0?null:spans[0];
 }
 static boolean styledFont(TextView text) {
   return hasFace(text,android.graphics.Typeface.MONOSPACE);
 }
 static boolean hasFace(TextView text,android.graphics.Typeface expected) {
   Object p=span(text);
   if(p==null)return false;
   try {
     java.lang.reflect.Field f=p.getClass().getDeclaredField("type");
     f.setAccessible(true);
     return f.get(p)==expected;
   }catch(Exception e){throw new AssertionError(e);}
 }
 @Test public void profileAndChoicePreviews() throws Exception {
   java.lang.reflect.Field f=tv.retwitch.mod.emotes.SvagaChat.class.getDeclaredField("fonts");
   f.setAccessible(true);
   ((java.util.Map)f.get(null)).put("Test Mono",android.graphics.Typeface.MONOSPACE);
   ((java.util.Map)f.get(null)).put("Test Serif",android.graphics.Typeface.SERIF);
   MockApi.withFont=true;
   SvagaHub.open(a);
   View root=latest();
   waitFor(()->styledFont(find(root,"myname")));
   tap(root,"Оформление ника");
   tap(root,"Цвет или пресет");
   ListAdapter rows=alert().getListView().getAdapter();
   TextView colored=(TextView)rows.getView(3,null,alert().getListView());
   assertEquals("test",colored.getText().toString());
   assertTrue(styledFont(colored));
   assertEquals(0xffff0000,firstColor(colored));
   for (int i:new int[]{4,5}) {
     TextView own=(TextView)rows.getView(i,colored,alert().getListView());
     assertTrue(hasFace(own,android.graphics.Typeface.SERIF));
   }
   assertTrue(styledFont((TextView)rows.getView(0,colored,alert().getListView())));
   alert().dismiss();
   tap(root,"Шрифт");
   ListView list=alert().getListView();
   TextView font=(TextView)list.getAdapter().getView(1,null,list);
   assertTrue(styledFont(font));
   assertEquals("Test Mono",font.getText().toString());
   assertEquals(0xff123456,firstColor(font));
   TextView standard=(TextView)list.getAdapter().getView(0,font,list);
   assertFalse(styledFont(standard));
   assertEquals(0xff123456,firstColor(standard));
   alert().dismiss();
   for (int i:new int[]{2,3}) {
     tap(root,"Цвет или пресет");
     alert().getListView().performItemClick(null,i,i);
     tap(root,"Шрифт");
     ListView choices=alert().getListView();
     TextView serif=(TextView)choices.getAdapter().getView(2,null,choices);
     assertTrue(hasFace(serif,android.graphics.Typeface.SERIF));
     assertEquals(i==2 ? 0xff9146ff : 0xffff0000,firstColor(serif));
     alert().dismiss();
   }
   assertNull(MockApi.body);
 }
 @Test public void paletteAndDirectGradient() throws Exception {
   SvagaHub.open(a);
   View root=latest();
   tap(root,"Оформление ника");
   for(String effect:new String[]{"Свечение","Обводка"}){
     tap(root,effect);
     View picker=latest();
     View square=described(picker,"Открыть палитру");
     View wheel=described(picker,"Палитра насыщенности и яркости");
     assertFalse(wheel.isShown());
     assertTrue(square.performClick());
     waitFor(()->wheel.isShown()&&wheel.getWidth()>0);
     assertTrue(described(picker,"Спектр оттенков").isShown());
     wheel.dispatchTouchEvent(MotionEvent.obtain(0,0,MotionEvent.ACTION_DOWN,0,0,0));
     wheel.dispatchTouchEvent(MotionEvent.obtain(0,5,MotionEvent.ACTION_UP,0,0,0));
     assertNotNull(find(picker,"#ffffff"));
     alert().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
   }
   tap(root,"Конструктор градиента");
   View page=latest();
   tap(page,"+ Добавить точку");
   tap(page,"Дублировать точку");
   assertNotNull(find(page,"Точка 3 из 4"));
   tap(page,"Удалить");
   tap(page,"Применить градиент");
   assertNotNull(find(root,"Настроить градиент"));
   assertNull(MockApi.body);
 }
 static final String GRADIENT = "linear-gradient(90deg, rgba(255,255,255,1) 0%, rgba(255,255,255,1) 9%, rgba(80,80,80,1) 9%,  rgba(80,80,80,1) 21%, rgba(255,255,255,1) 21%, rgba(253,255,255,1) 32%, rgba(0,138,0,1) 32%, rgba(0,138,0,1) 43%, rgba(0,138,0,1) 43%, rgba(0,138,0,1) 54%, rgba(0,138,0,1) 54%, rgba(0,138,0,1) 65%, rgba(255,255,255,1) 65%, rgba(255,255,255,1) 74%, rgba(80,80,80,1) 74%, rgba(80,80,80,1) 87%, rgba(255,255,255,1) 87%)";
 @Test public void viewerSlots() throws Exception {
   SvagaHub.open(a);
   View root=latest();
   tap(root,"Оформление ника");
   tap(root,"Сохранённые оформления");
   tap(latest(),"Слот 6");
   alert().getListView().performItemClick(null,0,0);
   tap(root,"Настроить градиент");
   View page=latest();
   assertNotNull(find(page,"Точка 1 из 17"));
   tap(page,"Применить градиент");
   tap(root,"Сохранённые оформления");
   tap(latest(),"Слот 6");
   alert().getListView().performItemClick(null,1,1);
   waitFor(()->find(latest(),"Перезаписать слот 6?")!=null);
   assertNull(MockApi.body);
   alert().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
   waitFor(()->MockApi.body!=null);
   assertEquals("PUT",MockApi.verb);
   assertEquals("/api/viewer/color-slots/6",MockApi.path);
   assertEquals(3,MockApi.body.length());
   assertEquals("gradient",MockApi.body.getString("kind"));
   assertEquals(GRADIENT,MockApi.body.getString("value"));
   JSONObject fx=MockApi.body.getJSONObject("name_effects");
   assertEquals("#04ff00",fx.getString("glow_color"));
   assertEquals(6,fx.getInt("glow_blur"));
   assertEquals("#000000",fx.getString("stroke_color"));
   assertEquals(1,fx.getInt("stroke_width"));
 }
 @Test public void localSlots() throws Exception {
   SvagaHub.open(a);
   View root=latest();
   tap(root,"Оформление ника");
   tap(root,"Цвет или пресет");
   alert().getListView().performItemClick(null,3,3);
   tap(root,"Сохранённые оформления");
   Dialog slots=org.robolectric.shadows.ShadowDialog.getLatestDialog();
   View page=latest();
   tap(page,"На устройстве");
   tap(page,"Слот 2");
   alert().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
   waitFor(()->find(slots.getWindow().getDecorView(),"myname")!=null);
   slots.onBackPressed();
   tap(root,"Цвет или пресет");
   alert().getListView().performItemClick(null,1,1);
   tap(root,"Сохранённые оформления");
   page=latest();
   tap(page,"На устройстве");
   tap(page,"Слот 2");
   alert().getListView().performItemClick(null,0,0);
   waitFor(()->find(root,"test")!=null);
   assertNull(MockApi.body);
 }
 static int firstColor(TextView view)throws Exception {
   Object p=span(view);
   assertNotNull(p);
   java.lang.reflect.Field fixed=p.getClass().getDeclaredField("fixed");
   fixed.setAccessible(true);
   Object paint=fixed.get(p);
   java.lang.reflect.Field colors=paint.getClass().getDeclaredField("colors");
   colors.setAccessible(true);
   if (colors.get(paint)!=null) return ((int[])colors.get(paint))[0];
   java.lang.reflect.Field color=paint.getClass().getDeclaredField("color");
   color.setAccessible(true);
   return color.getInt(paint);
 }
 @Test public void liveColorBeforeConfirmAndCancel()throws Exception{
   SvagaHub.open(a);
   View root=latest();
   tap(root,"Оформление ника");
   tap(root,"Конструктор градиента");
   View page=latest();
   tap(page,"Цвет точки");
   View color=latest();
   TextView nick=find(color,"myname");
   assertEquals(0xff9146ff,firstColor(nick));
   EditText hex=(EditText)find(color,"#9146ff");
   hex.setText("#ff0000");
   assertEquals(0xffff0000,firstColor(nick));
   described(color,"Открыть палитру").performClick();
   View field=described(color,"Палитра насыщенности и яркости");
   waitFor(()->field.isShown()&&field.getWidth()>0);
   field.dispatchTouchEvent(MotionEvent.obtain(0,0,MotionEvent.ACTION_DOWN,0,0,0));
   field.dispatchTouchEvent(MotionEvent.obtain(0,2,MotionEvent.ACTION_MOVE,0,field.getHeight(),0));
   assertEquals(0xff000000,firstColor(nick));
   field.dispatchTouchEvent(MotionEvent.obtain(0,5,MotionEvent.ACTION_UP,0,0,0));
   assertEquals(0xffffffff,firstColor(nick));
   alert().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
   assertEquals(0xff9146ff,firstColor(find(page,"myname")));
   assertNull(MockApi.body);
 }
}
