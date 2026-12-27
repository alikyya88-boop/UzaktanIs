package com.uzaktanis.app;
import android.app.Activity; import android.graphics.*; import android.view.*; import org.json.*; import java.util.*; import java.io.*; import java.nio.file.*;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @org.robolectric.annotation.Config(sdk=34, qualifiers="w360dp-h740dp-xhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class ShotTest {
 void shot(Activity a,String n) throws Exception { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); View v=a.getWindow().getDecorView(); int w=720,h=1480;
  v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY)); v.layout(0,0,w,h);
  ViewGroup q=(ViewGroup)a.findViewById(android.R.id.content); if(q.getChildAt(0) instanceof android.widget.ScrollView){System.out.println("scroll "+q.getChildAt(0).getScrollY()); q.getChildAt(0).scrollTo(0,0);}
  Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888); v.draw(new Canvas(b)); try(FileOutputStream o=new FileOutputStream("/tmp/shots/"+n+".jpg")){b.compress(Bitmap.CompressFormat.JPEG,75,o);} }
 @Test public void run() throws Exception {
  android.content.Context c=RuntimeEnvironment.getApplication(); long now=System.currentTimeMillis();
  JSONArray a=new JSONObject(new String(Files.readAllBytes(Paths.get("/tmp/jobs.json")),"UTF-8")).getJSONArray("jobs"); List<Job> l=new ArrayList<>();
  for(int i=0;i<a.length();i++){JSONObject x=a.getJSONObject(i); Job j=new Job(); j.key=x.getString("k"); j.dupKey=x.getString("dk"); j.source=i==5?"RemoteJobs.org":x.getString("s"); j.title=x.getString("t"); j.company=x.getString("c"); j.location=x.getString("l"); j.jobType=x.getString("jt"); j.salary=x.getString("sal"); j.url=x.getString("u"); j.applyUrl=x.getString("au"); j.descHtml=x.getString("d"); j.pubTs=x.getLong("ts"); j.elig=x.getInt("e"); j.checked=1; j.titleTr=j.title; l.add(j);}
  Engine.prefs(c).edit().putLong("lastRefresh",now).commit(); Db.get(c).insertAll(l,now);
  MainActivity m=Robolectric.buildActivity(MainActivity.class).setup().get(); shot(m,"1");
  System.out.println("all "+m.items.size()+" focus "+m.search.hasFocus());
  m.trOnlyBtn.performClick(); System.out.println("only "+m.items.size()); shot(m,"2");
  Map<String,Integer> k=new TreeMap<>(); for(Job j:m.items) k.merge(j.location,1,Integer::sum); System.out.println(k.keySet());
  Set<String> hid=new TreeSet<>(); for(Job j:m.all) if(!m.items.contains(j)) hid.add(j.location); System.out.println("HID "+hid);
  m.search.setText("müşteri"); int n1=m.items.size(); m.search.setText("MUSTERI"); System.out.println("müşteri "+n1+"="+m.items.size()); 
  m.trOnlyBtn.performClick(); m.search.setText("python engineer"); System.out.println("py "+m.items.size()); shot(m,"3");
  int al=m.all.size(), it=m.items.size(); m.move(m.items.get(0),Db.FAV); System.out.println("move "+al+">"+m.all.size()+" "+it+">"+m.items.size());
  m.tabs[1].performClick(); System.out.println("world "+m.items.size()+" btn "+m.trOnlyBtn.getVisibility()); m.search.setText("zzzqq"); shot(m,"4"); m.clear.performClick(); System.out.println("cleared "+m.items.size()+"/"+m.all.size());
  android.content.Intent in=new android.content.Intent(c,DetailActivity.class).putExtra("key",l.get(5).key); shot(Robolectric.buildActivity(DetailActivity.class,in).setup().get(),"5");
 }}
