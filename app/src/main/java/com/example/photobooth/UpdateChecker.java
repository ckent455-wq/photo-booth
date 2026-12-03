package com.example.photobooth;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Checks the project's public GitHub releases. Android verifies the APK signature on install. */
final class UpdateChecker {
    private static final String API="https://api.github.com/repos/ckent455-wq/photo-booth/releases/latest";
    private static final String ASSET_PREFIX="https://github.com/ckent455-wq/photo-booth/releases/download/";
    private static final String PREFS="updater", DOWNLOAD="download_id";
    private final Activity activity;
    private final DownloadManager downloads;
    private boolean registered;
    private boolean askingToInstall;
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            long id=intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID,-1);
            if(id==savedId())showDownloaded(id);
        }
    };

    UpdateChecker(Activity activity){this.activity=activity;downloads=(DownloadManager)activity.getSystemService(Context.DOWNLOAD_SERVICE);}
    void register(){IntentFilter f=new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);if(Build.VERSION.SDK_INT>=33)activity.registerReceiver(receiver,f,Context.RECEIVER_EXPORTED);else activity.registerReceiver(receiver,f);registered=true;}
    void unregister(){if(registered){activity.unregisterReceiver(receiver);registered=false;}}
    private long savedId(){return activity.getSharedPreferences(PREFS,0).getLong(DOWNLOAD,-1);}
    private void clearId(){activity.getSharedPreferences(PREFS,0).edit().remove(DOWNLOAD).apply();}
    private void message(String text){Toast.makeText(activity,text,Toast.LENGTH_LONG).show();}
    private boolean alive(){return !activity.isFinishing()&&!activity.isDestroyed();}

    void check(){
        message("Checking for updates…");
        new Thread(()->{
            try{
                HttpURLConnection connection=(HttpURLConnection)new URL(API).openConnection();
                connection.setConnectTimeout(15000);connection.setReadTimeout(15000);
                connection.setRequestProperty("Accept","application/vnd.github+json");connection.setRequestProperty("User-Agent","Traingle-PhotoBooth");
                if(connection.getResponseCode()!=200)throw new Exception("GitHub returned HTTP "+connection.getResponseCode());
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(InputStream in=connection.getInputStream()){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(bytes.size()+n>1024*1024)throw new Exception("Release information is too large");bytes.write(buffer,0,n);}}finally{connection.disconnect();}
                JSONObject release=new JSONObject(bytes.toString("UTF-8"));String tag=release.getString("tag_name");
                String current=activity.getPackageManager().getPackageInfo(activity.getPackageName(),0).versionName;
                int comparison=compareVersions(tag,current);
                String url=null;JSONArray assets=release.getJSONArray("assets");
                for(int i=0;i<assets.length();i++){JSONObject asset=assets.getJSONObject(i);String name=asset.optString("name"),candidate=asset.optString("browser_download_url");if(name.toLowerCase(java.util.Locale.ROOT).endsWith(".apk")&&candidate.startsWith(ASSET_PREFIX)&&"uploaded".equals(asset.optString("state"))){url=candidate;break;}}
                final String assetUrl=url;
                activity.runOnUiThread(()->{if(!alive())return;if(comparison<=0){new AlertDialog.Builder(activity).setTitle("You're up to date").setMessage("Installed version: "+current+"\nLatest release: "+tag).setPositiveButton("OK",null).show();}else if(assetUrl==null){new AlertDialog.Builder(activity).setTitle("Update unavailable").setMessage("Release "+tag+" doesn't have an Android APK attached.").setPositiveButton("OK",null).show();}else{new AlertDialog.Builder(activity).setTitle("Update available: "+tag).setMessage("Download the latest Photo Booth release? Android will ask you to confirm installation.").setPositiveButton("Download",(d,w)->download(assetUrl,tag)).setNegativeButton("Not now",null).show();}});
            }catch(Exception e){activity.runOnUiThread(()->{if(alive())new AlertDialog.Builder(activity).setTitle("Couldn't check for updates").setMessage("Check your internet connection and try again. "+e.getMessage()).setPositiveButton("OK",null).show();});}
        },"release-check").start();
    }

    static int compareVersions(String left,String right){
        String a=left.replaceFirst("^[vV]", ""),b=right.replaceFirst("^[vV]", "");
        if(!a.matches("[0-9]+(\\.[0-9]+)*")||!b.matches("[0-9]+(\\.[0-9]+)*"))throw new IllegalArgumentException("Unsupported release version");
        String[] x=a.split("\\."),y=b.split("\\.");
        for(int i=0;i<Math.max(x.length,y.length);i++){java.math.BigInteger n=i<x.length?new java.math.BigInteger(x[i]):java.math.BigInteger.ZERO;java.math.BigInteger m=i<y.length?new java.math.BigInteger(y[i]):java.math.BigInteger.ZERO;int c=n.compareTo(m);if(c!=0)return c;}return 0;
    }

    private void download(String url,String tag){
        try{long old=savedId();if(old!=-1)downloads.remove(old);DownloadManager.Request request=new DownloadManager.Request(Uri.parse(url));request.setTitle("Photo Booth "+tag);request.setDescription("Downloading app update");request.setMimeType("application/vnd.android.package-archive");request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);request.setDestinationInExternalFilesDir(activity,Environment.DIRECTORY_DOWNLOADS,"photo-booth-"+tag.replaceAll("[^A-Za-z0-9._-]", "")+".apk");long id=downloads.enqueue(request);activity.getSharedPreferences(PREFS,0).edit().putLong(DOWNLOAD,id).apply();message("Downloading update…");}catch(Exception e){message("Could not start the download.");}
    }
    void resume(){long id=savedId();if(id!=-1&&!askingToInstall)showDownloaded(id);}
    private void showDownloaded(long id){
        if(!alive()||askingToInstall)return;
        try(Cursor c=downloads.query(new DownloadManager.Query().setFilterById(id))){
            if(c==null||!c.moveToFirst()){clearId();return;}int status=c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            if(status==DownloadManager.STATUS_FAILED){clearId();message("Update download failed. Try again.");return;}if(status!=DownloadManager.STATUS_SUCCESSFUL)return;
            Uri uri=downloads.getUriForDownloadedFile(id);if(uri==null){clearId();message("Could not open the downloaded update.");return;}
            askingToInstall=true;
            if(!activity.getPackageManager().canRequestPackageInstalls()){
                new AlertDialog.Builder(activity).setTitle("Allow app updates").setMessage("Android requires permission for Photo Booth to install its downloaded update. Enable it in the next screen, then return here.").setPositiveButton("Open settings",(d,w)->{askingToInstall=false;Intent settings=new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.getPackageName()));activity.startActivity(settings);}).setNegativeButton("Not now",(d,w)->{askingToInstall=false;clearId();}).setOnCancelListener(d->{askingToInstall=false;clearId();}).show();
            }else{
                new AlertDialog.Builder(activity).setTitle("Install update?").setMessage("Android will verify and confirm the update. Your templates and settings will remain in place.").setPositiveButton("Continue",(d,w)->{askingToInstall=false;clearId();try{Intent install=new Intent(Intent.ACTION_VIEW);install.setDataAndType(uri,"application/vnd.android.package-archive");install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);activity.startActivity(install);}catch(Exception e){message("Could not open Android's installer.");}}).setNegativeButton("Not now",(d,w)->{askingToInstall=false;clearId();}).setOnCancelListener(d->{askingToInstall=false;clearId();}).show();
            }
        }catch(Exception e){clearId();message("Could not read the downloaded update.");}
    }
}
