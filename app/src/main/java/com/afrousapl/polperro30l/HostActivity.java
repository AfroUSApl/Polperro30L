package com.afrousapl.polperro30l;
import android.app.Activity;import android.appwidget.*;import android.content.ComponentName;import android.os.Bundle;import android.widget.*;
public class HostActivity extends Activity {
  protected void onCreate(Bundle b){super.onCreate(b);int k=getIntent().getIntExtra("m",0);
    if(k>0){PhoneTimer.set(this,k,getIntent().getBooleanExtra("on",false));finish();return;}
    new Thread(()->{for(String u:new String[]{"https://github.com/AfroUSApl/Polperro30L/releases/latest/download/update.json","https://github.com/AfroUSApl/Polperro30L/releases/latest/download/Polperro30L.apk"})try{App.log("NET ok "+Updater.get(u,60_000_000).length);}catch(Exception e){App.log("NET fail "+e);}
      try{javax.net.ssl.SSLContext s=javax.net.ssl.SSLContext.getInstance("TLS");s.init(null,null,null);for(String u:new String[]{"https://github.com/AfroUSApl","https://release-assets.githubusercontent.com/","https://docs.google.com/forms/"}){javax.net.ssl.HttpsURLConnection h=(javax.net.ssl.HttpsURLConnection)new java.net.URL(u).openConnection();boolean own=true;try{h.getResponseCode();}catch(Exception e){own=false;App.log("own list "+e);}
        javax.net.ssl.HttpsURLConnection g=(javax.net.ssl.HttpsURLConnection)new java.net.URL(u).openConnection();g.setSSLSocketFactory(s.getSocketFactory());try{App.log(u+" with roots "+own+", phone alone "+g.getResponseCode());}catch(Exception e){App.log(u+" with roots "+own+", phone alone FAILS "+e.getMessage());}}}catch(Exception e){App.log("x "+e);}
    }).start();
    Unit.show(this,9,"Water tank","It is full or not in place. Empty it and put it back.");
    AppWidgetHost h=new AppWidgetHost(this,77);AppWidgetManager m=AppWidgetManager.getInstance(this);float d=getResources().getDisplayMetrics().density;
    LinearLayout col=new LinearLayout(this);col.setOrientation(1);col.setBackgroundColor(0xFF5B7FA6);setContentView(col);
    Object[][] rows={{PowerWidget.Button.class,72,84,PowerWidget.Humidity.class,72,84,PowerWidget.Small.class,155,84},{PowerWidget.Target.class,155,84,PowerWidget.class,210,84},{PowerWidget.Modes.class,330,84},{PowerWidget.Panel.class,330,176}};
    for(Object[] r:rows){LinearLayout l=new LinearLayout(this);col.addView(l);for(int i=0;i<r.length;i+=3){int id=h.allocateAppWidgetId();ComponentName n=new ComponentName(this,(Class<?>)r[i]);m.bindAppWidgetIdIfAllowed(id,n);
        AppWidgetHostView v=h.createView(getApplicationContext(),id,m.getAppWidgetInfo(id));v.setPadding(0,0,0,0);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams((int)((int)r[i+1]*d),(int)((int)r[i+2]*d));p.setMargins(12,14,0,0);l.addView(v,p);}}
    h.startListening();}
}
