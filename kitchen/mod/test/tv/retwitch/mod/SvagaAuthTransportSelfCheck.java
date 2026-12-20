package tv.retwitch.mod;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
/** Run in a standalone JVM. All HTTPS requests are handled by local fixtures. */
public class SvagaAuthTransportSelfCheck {
 static class TestConnection extends HttpURLConnection {
  ByteArrayOutputStream sent=new ByteArrayOutputStream();
  TestConnection(URL u){super(u);}
  public void connect(){}
  public void disconnect(){}
  public boolean usingProxy(){return false;}
  public OutputStream getOutputStream(){return sent;}
  public int getResponseCode(){return 200;}
  public InputStream getInputStream() throws IOException {
   assert "svagaplus.com".equals(url.getHost());
   String response;
   if (url.getPath().equals("/api/auth/twitch/viewer")){
    assert getRequestMethod().equals("POST");
    assert getRequestProperty("Authorization")==null;
    assert getRequestProperty("Content-Type").startsWith("application/json");
    JSONObject body=new JSONObject(new String(sent.toByteArray(),StandardCharsets.UTF_8));
    assert body.getString("twitch_code").equals("test");
    assert body.getString("redirect_uri").equals("https://svagaplus.com/viewer-connect");
    response="{\"success\":true,\"token\":\"Bearer sample\",\"data\":{\"telegram_linked\":false}}";
   }else{
    assert url.getPath().equals("/api/viewer/me")&&getRequestMethod().equals("GET");
    assert "Bearer sample".equals(getRequestProperty("Authorization"));
    response="{\"success\":true,\"data\":{\"twitch_username\":\"fixture\"}}";
   }
   return new ByteArrayInputStream(response.getBytes(StandardCharsets.UTF_8));
  }
 }
 public static void main(String[] args)throws Exception{
  URL.setURLStreamHandlerFactory(s->s.equals("https")?new URLStreamHandler(){
   protected URLConnection openConnection(URL u){return new TestConnection(u);}
  }:null);
  JSONObject body=new JSONObject().put("twitch_code","test").put("redirect_uri", "https://svagaplus.com/viewer-connect");
  String token=SvagaSession.viewerToken(SvagaApi.request("POST","/api/auth/twitch/viewer",null,body,null));
  assert token.equals("sample");
  assert SvagaApi.get("/api/viewer/me",token).getJSONObject("data").getString("twitch_username").equals("fixture");
  System.out.println("Exchange request, envelope parsing and authenticated GET verified with local HTTPS fixtures");
 }
}
