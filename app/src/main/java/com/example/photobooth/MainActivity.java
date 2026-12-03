package com.example.photobooth;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.*;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaActionSound;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Size;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;

public class MainActivity extends Activity {
    private Bitmap template;
    private final RectF[] slots = new RectF[3];
    private final ArrayList<Bitmap> photos = new ArrayList<>();
    private LinearLayout root;
    private FrameLayout cameraFrame;
    private TextureView preview;
    private TextView countdown;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private ImageReader reader;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean capturing = false;
    private int orientation;
    private Bitmap resultImage;
    private Uri savedUri;
    private boolean editingResult;
    private TextView progress;
    private MediaActionSound shutterSound;
    private UpdateChecker updater;
    private int adminTaps;
    private long lastAdminTap;
    private int retakeIndex=-1;
    private int captureGeneration;
    private boolean resultVisible;
    private final Runnable resetResult=()->{if(resultVisible){photos.clear();resultImage=null;savedUri=null;showHome();}};
    private int countdownSeconds(){return getPreferences(0).getInt("countdown_seconds",3);}
    private void stopResultTimer(){resultVisible=false;handler.removeCallbacks(resetResult);}
    private void restartResultTimer(){handler.removeCallbacks(resetResult);if(resultVisible)handler.postDelayed(resetResult,90000);}
    @Override public boolean dispatchTouchEvent(MotionEvent event){if(resultVisible&&event.getAction()==MotionEvent.ACTION_DOWN)restartResultTimer();return super.dispatchTouchEvent(event);}
    private static final int INK=0xff29213d, MUTED=0xff756c80, CREAM=0xfffff8f1, ACCENT=0xff714cd6;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        updater=new UpdateChecker(this);updater.register();
        shutterSound=new MediaActionSound();shutterSound.load(MediaActionSound.SHUTTER_CLICK);
        resetSlots();
        try { template = BitmapFactory.decodeFile(new File(getFilesDir(), "template.png").getAbsolutePath()); } catch (Exception ignored) {}
        String saved = getPreferences(0).getString("slots", "");
        try { String[] v = saved.split(","); for (int i=0;i<3;i++) slots[i].set(Float.parseFloat(v[i*4]),Float.parseFloat(v[i*4+1]),Float.parseFloat(v[i*4+2]),Float.parseFloat(v[i*4+3])); } catch (Exception ignored) { resetSlots(); }
        getWindow().setStatusBarColor(CREAM); getWindow().setNavigationBarColor(CREAM); getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        showSplash();
    }
    private void showSplash(){
        getWindow().setStatusBarColor(0xff29213d);getWindow().setNavigationBarColor(0xff29213d);getWindow().getDecorView().setSystemUiVisibility(0);
        FrameLayout screen=new FrameLayout(this);screen.setBackgroundColor(0xff29213d);setContentView(screen);
        LinearLayout center=new LinearLayout(this);center.setOrientation(LinearLayout.VERTICAL);center.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams centerParams=new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER);screen.addView(center,centerParams);
        View mark=new View(this){final Paint paint=new Paint(3);@Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight();Path p=new Path();p.moveTo(w*.5f,h*.07f);p.lineTo(w*.94f,h*.87f);p.lineTo(w*.06f,h*.87f);p.close();paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(6));paint.setStrokeJoin(Paint.Join.ROUND);paint.setColor(0xffffcba8);c.drawPath(p,paint);paint.setColor(0xffb79aff);c.drawCircle(w*.5f,h*.55f,dp(7),paint);}};
        center.addView(mark,new LinearLayout.LayoutParams(dp(100),dp(100)));gap(center,22);
        TextView name=label("TRAINGLE",27,Color.WHITE);name.setTypeface(android.graphics.Typeface.create("sans-serif-rounded",1));name.setLetterSpacing(.2f);name.setGravity(Gravity.CENTER);center.addView(name);
        TextView studios=label("S T U D I O S",12,0xffd3c6e8);studios.setGravity(Gravity.CENTER);center.addView(studios);
        TextView footer=label("A LITTLE MOMENT IS A BIG DEAL",10,0xffb4a7c6);footer.setLetterSpacing(.12f);footer.setGravity(Gravity.CENTER);FrameLayout.LayoutParams footerParams=new FrameLayout.LayoutParams(-1,dp(48),Gravity.BOTTOM);footerParams.bottomMargin=dp(30);screen.addView(footer,footerParams);
        handler.postDelayed(()->{if(!isFinishing()&&!isDestroyed())showHome();},1700);
    }
    private void resetSlots() { for (int i=0;i<3;i++) slots[i]=new RectF(.15f,.08f+i*.30f,.85f,.32f+i*.30f); }
    private void saveSlots() { StringBuilder s=new StringBuilder(); for(RectF r:slots) s.append(r.left).append(',').append(r.top).append(',').append(r.right).append(',').append(r.bottom).append(','); getPreferences(0).edit().putString("slots",s.toString()).apply(); }
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private GradientDrawable shape(int color, int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView label(String text,int size,int color){TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color);return t;}
    private TextView button(String text, boolean primary, Runnable action) { TextView b=label(text,16,primary?Color.WHITE:INK); b.setTypeface(android.graphics.Typeface.create("sans-serif-rounded",1));b.setGravity(Gravity.CENTER);GradientDrawable bg=shape(primary?ACCENT:0xffffffff,28);if(!primary)bg.setStroke(dp(1),0xffe5dcef);b.setBackground(bg);b.setElevation(dp(primary?4:1));b.setMinHeight(dp(54));b.setOnClickListener(v -> action.run()); return b; }
    private LinearLayout page(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(24),dp(16),dp(24),dp(18));l.setBackgroundColor(CREAM);l.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(dp(24)+insets.getSystemWindowInsetLeft(),dp(16)+insets.getSystemWindowInsetTop(),dp(24)+insets.getSystemWindowInsetRight(),dp(18)+insets.getSystemWindowInsetBottom());return insets;});setContentView(l);return l;}
    private void gap(LinearLayout l,int h){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    private void addButton(LinearLayout l,TextView b){l.addView(b,new LinearLayout.LayoutParams(-1,dp(54)));}
    private void requestStart(){if(template==null){toast("The photo booth isn't ready yet. Please ask the host.");return;} saveSlots();if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.CAMERA},2);else startBooth();}
    private void hiddenSettings(View view,boolean fromResult){view.setOnClickListener(v->{long now=android.os.SystemClock.elapsedRealtime();if(now-lastAdminTap>1000)adminTaps=0;lastAdminTap=now;if(++adminTaps>=5){adminTaps=0;editingResult=fromResult;showEditor();}});}
    private void restoreSystemBars(){getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);getWindow().setStatusBarColor(CREAM);getWindow().setNavigationBarColor(CREAM);}
    private void showHome(){stopResultTimer();retakeIndex=-1;capturing=false;closeCamera();getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        FrameLayout screen=new FrameLayout(this);screen.setBackgroundColor(0xff29213d);setContentView(screen);
        if(template!=null){ImageView image=new ImageView(this);image.setImageBitmap(template);image.setScaleType(ImageView.ScaleType.FIT_CENTER);screen.addView(image,new FrameLayout.LayoutParams(-1,-1));}else{TextView empty=label("Please ask the host to set up the photo booth",18,Color.WHITE);empty.setGravity(Gravity.CENTER);screen.addView(empty,new FrameLayout.LayoutParams(-1,-1));}
        FrameLayout cameraButton=new FrameLayout(this);GradientDrawable circle=shape(Color.WHITE,100);circle.setStroke(dp(4),0xffe5d5ff);cameraButton.setBackground(circle);cameraButton.setElevation(dp(10));cameraButton.setContentDescription("Start photo booth");cameraButton.setClickable(true);cameraButton.setOnClickListener(v->requestStart());
        ImageView icon=new ImageView(this);icon.setImageResource(com.example.photobooth.R.mipmap.ic_launcher);icon.setScaleType(ImageView.ScaleType.FIT_CENTER);FrameLayout.LayoutParams iconParams=new FrameLayout.LayoutParams(dp(82),dp(82),Gravity.CENTER);cameraButton.addView(icon,iconParams);
        FrameLayout.LayoutParams buttonParams=new FrameLayout.LayoutParams(dp(112),dp(112),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);buttonParams.bottomMargin=dp(30);screen.addView(cameraButton,buttonParams);
        android.animation.ObjectAnimator pulse=android.animation.ObjectAnimator.ofPropertyValuesHolder(cameraButton,android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X,1f,1.08f,1f),android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y,1f,1.08f,1f));pulse.setDuration(1800);pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);pulse.start();cameraButton.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){}public void onViewDetachedFromWindow(View v){pulse.cancel();}});
        View secret=new View(this);secret.setContentDescription(null);FrameLayout.LayoutParams secretParams=new FrameLayout.LayoutParams(dp(100),dp(100),Gravity.TOP|Gravity.START);hiddenSettings(secret,false);screen.addView(secret,secretParams);
    }
    private void showEditor() {
        stopResultTimer();restoreSystemBars();capturing=false; closeCamera();
        root=page();TextView back=label("←  BACK",14,ACCENT);back.setTypeface(null,1);back.setMinHeight(dp(40));back.setGravity(Gravity.CENTER_VERTICAL);back.setOnClickListener(v->{if(editingResult){editingResult=false;showResult();}else showHome();});root.addView(back);gap(root,8);TextView title=label("Your template ✨",30,INK);title.setTypeface(android.graphics.Typeface.create("sans-serif-rounded",1));root.addView(title);gap(root,6);root.addView(label("Drag to move • pull a corner to resize",14,MUTED));gap(root,14);
        root.addView(new Editor(this),new LinearLayout.LayoutParams(-1,0,1));gap(root,12);
        LinearLayout tools=new LinearLayout(this);tools.setOrientation(LinearLayout.HORIZONTAL);TextView choose=button(template==null?"＋  Choose template":"＋  Change",false,() -> { Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(i, 1); });tools.addView(choose,new LinearLayout.LayoutParams(0,dp(54),1));
        if(template!=null){View space=new View(this);tools.addView(space,new LinearLayout.LayoutParams(dp(10),1));TextView detect=button("✦  Auto-align",false,()->{if(detectSlots()){saveSlots();showEditor();toast("Photo spaces detected");}else toast("Couldn't find three clear light boxes. Adjust them by hand.");});tools.addView(detect,new LinearLayout.LayoutParams(0,dp(54),1));}root.addView(tools);gap(root,10);
        LinearLayout settings=new LinearLayout(this);settings.addView(button("◷  "+countdownSeconds()+" sec timer",false,()->{String[] options={"3 seconds","5 seconds","10 seconds"};int[] values={3,5,10};int current=countdownSeconds()==5?1:countdownSeconds()==10?2:0;new android.app.AlertDialog.Builder(this).setTitle("Countdown before each photo").setSingleChoiceItems(options,current,(dialog,which)->{getPreferences(0).edit().putInt("countdown_seconds",values[which]).apply();dialog.dismiss();showEditor();}).setNegativeButton("Cancel",null).show();}),new LinearLayout.LayoutParams(0,dp(54),1));View settingsGap=new View(this);settings.addView(settingsGap,new LinearLayout.LayoutParams(dp(10),1));settings.addView(button("↻  Updates",false,()->updater.check()),new LinearLayout.LayoutParams(0,dp(54),1));root.addView(settings);gap(root,10);
        addButton(root,button("Done  →",true,() -> {saveSlots();if(editingResult&&photos.size()==3){editingResult=false;finishPhoto();}else showHome();}));
    }
    @Override protected void onActivityResult(int request, int result, Intent data) { super.onActivityResult(request,result,data); if(request!=1||result!=RESULT_OK||data==null)return; try(InputStream in=getContentResolver().openInputStream(data.getData())) { Bitmap b=BitmapFactory.decodeStream(in); if(b==null) throw new IOException(); int max=Math.max(b.getWidth(),b.getHeight()); if(max>2400) b=Bitmap.createScaledBitmap(b,Math.max(1,b.getWidth()*2400/max),Math.max(1,b.getHeight()*2400/max),true); try(FileOutputStream out=openFileOutput("template.png",MODE_PRIVATE)){ b.compress(Bitmap.CompressFormat.PNG,100,out); } template=b; resetSlots(); boolean found=detectSlots(); saveSlots(); showEditor(); toast(found?"Photo spaces detected—adjust if needed":"Move the boxes onto your photo spaces"); } catch(Exception e){ toast("Could not open this image"); } }
    // Find large, solid, light rectangles. Ignore decorative text and non-rectangular highlights.
    private boolean detectSlots(){
        int w=400,h=Math.max(1,Math.round(template.getHeight()*400f/template.getWidth()));
        if(h>1000){w=Math.max(1,Math.round(w*1000f/h));h=1000;}
        Bitmap scaled=Bitmap.createScaledBitmap(template,w,h,false);int[] pixels=new int[w*h];scaled.getPixels(pixels,0,w,0,0,w,h);if(scaled!=template)scaled.recycle();
        boolean[] visited=new boolean[w*h];int[] queue=new int[w*h];ArrayList<RectF> candidates=new ArrayList<>();ArrayList<Integer> areas=new ArrayList<>();
        for(int start=0;start<pixels.length;start++){
            if(visited[start]||!lightPixel(pixels[start]))continue;
            int head=0,tail=0;queue[tail++]=start;visited[start]=true;int minX=w,maxX=0,minY=h,maxY=0;
            while(head<tail){int at=queue[head++],x=at%w,y=at/w;minX=Math.min(minX,x);maxX=Math.max(maxX,x);minY=Math.min(minY,y);maxY=Math.max(maxY,y);
                if(x>0)tail=enqueue(at-1,pixels,visited,queue,tail);if(x+1<w)tail=enqueue(at+1,pixels,visited,queue,tail);if(y>0)tail=enqueue(at-w,pixels,visited,queue,tail);if(y+1<h)tail=enqueue(at+w,pixels,visited,queue,tail);
            }
            int bw=maxX-minX+1,bh=maxY-minY+1,box=bw*bh;float ratio=bw/(float)bh;
            if(bw>=w*.12f&&bh>=h*.06f&&box>=w*h*.012f&&box<=w*h*.50f&&tail>=box*.84f&&ratio>.35f&&ratio<3.5f){candidates.add(new RectF(minX/(float)w,minY/(float)h,(maxX+1f)/w,(maxY+1f)/h));areas.add(box);}
        }
        if(candidates.size()<3)return false;ArrayList<Integer> order=new ArrayList<>();for(int i=0;i<candidates.size();i++)order.add(i);Collections.sort(order,(a,b)->Integer.compare(areas.get(b),areas.get(a)));ArrayList<RectF> selected=new ArrayList<>();for(int i=0;i<3;i++)selected.add(candidates.get(order.get(i)));Collections.sort(selected,(a,b)->Float.compare(a.top,b.top));for(int i=0;i<3;i++)slots[i].set(selected.get(i));return true;
    }
    private boolean lightPixel(int c){int r=Color.red(c),g=Color.green(c),b=Color.blue(c);return Color.alpha(c)>220&&r>215&&g>205&&b>190&&Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<55;}
    private int enqueue(int i,int[] pixels,boolean[] visited,int[] queue,int tail){if(!visited[i]){visited[i]=true;if(lightPixel(pixels[i]))queue[tail++]=i;}return tail;}
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){ super.onRequestPermissionsResult(request,permissions,results); if(request==2 && results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED) startBooth(); else if(request==2) toast("Camera permission is needed to take photos"); }
    private class Editor extends View {
        Paint p=new Paint(3); RectF bounds=new RectF(); int selected=-1; boolean resize; float lastX,lastY;
        Editor(Context c){super(c);}
        void fit(){ if(template==null)return; float scale=Math.min(getWidth()/(float)template.getWidth(),getHeight()/(float)template.getHeight()); float w=template.getWidth()*scale,h=template.getHeight()*scale; bounds.set((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2); }
        protected void onDraw(Canvas c){ super.onDraw(c); c.drawColor(0xfff2e5dc); if(template==null){p.setColor(0xff9d776d);p.setTextSize(dp(16));p.setTextAlign(Paint.Align.CENTER); c.drawText("Your template will appear here",getWidth()/2f,getHeight()/2f,p);p.setTextAlign(Paint.Align.LEFT);return;} fit(); p.setColor(Color.WHITE); c.drawBitmap(template,null,bounds,p); for(int i=0;i<3;i++){ RectF r=screen(slots[i]); p.setColor(0x99d65c49);p.setStyle(Paint.Style.FILL);c.drawRect(r,p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(Color.WHITE);c.drawRect(r,p);p.setStyle(Paint.Style.FILL);p.setTextSize(dp(20));c.drawText(""+(i+1),r.left+dp(8),r.top+dp(24),p); c.drawCircle(r.right,r.bottom,dp(9),p); } }
        RectF screen(RectF r){return new RectF(bounds.left+r.left*bounds.width(),bounds.top+r.top*bounds.height(),bounds.left+r.right*bounds.width(),bounds.top+r.bottom*bounds.height());}
        public boolean onTouchEvent(android.view.MotionEvent e){ if(template==null)return false; fit(); float x=e.getX(),y=e.getY(); if(e.getAction()==MotionEvent.ACTION_DOWN){ for(int i=2;i>=0;i--){RectF r=screen(slots[i]); if(r.contains(x,y) || (Math.abs(x-r.right)<35 && Math.abs(y-r.bottom)<35)){selected=i;resize=Math.abs(x-r.right)<45 && Math.abs(y-r.bottom)<45; lastX=x;lastY=y;return true;}} } else if(e.getAction()==MotionEvent.ACTION_MOVE && selected>=0){RectF r=slots[selected];float dx=(x-lastX)/bounds.width(),dy=(y-lastY)/bounds.height(); if(resize){r.right=Math.max(r.left+.08f,Math.min(1,r.right+dx));r.bottom=Math.max(r.top+.08f,Math.min(1,r.bottom+dy));}else{dx=Math.max(-r.left,Math.min(1-r.right,dx));dy=Math.max(-r.top,Math.min(1-r.bottom,dy));r.offset(dx,dy);} lastX=x;lastY=y;invalidate();return true;} else if(e.getAction()==MotionEvent.ACTION_UP){selected=-1;saveSlots();return true;} return true; }
    }
    private void startBooth(){startBooth(-1);}
    private void startBooth(int replace){
        stopResultTimer();restoreSystemBars();editingResult=false;retakeIndex=replace;if(replace<0)photos.clear(); capturing=true; cameraFrame=new FrameLayout(this);cameraFrame.setBackgroundColor(Color.BLACK); preview=new TextureView(this); cameraFrame.addView(preview,new FrameLayout.LayoutParams(-1,-1)); countdown=new TextView(this); countdown.setTextColor(Color.WHITE);countdown.setTextSize(100);countdown.setTypeface(null,1);countdown.setShadowLayer(12,0,2,Color.BLACK);countdown.setGravity(Gravity.CENTER); cameraFrame.addView(countdown,new FrameLayout.LayoutParams(-1,-1)); TextView cancel=button("✕",false,()->{if(retakeIndex>=0){capturing=false;closeCamera();retakeIndex=-1;showResult();}else showHome();}); FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(dp(54),dp(54),Gravity.TOP|Gravity.END);cp.setMargins(0,dp(18),dp(20),0);cameraFrame.addView(cancel,cp);progress=label("●   ○   ○",22,Color.WHITE);progress.setGravity(Gravity.CENTER);progress.setShadowLayer(8,0,1,Color.BLACK);FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(-1,dp(70),Gravity.BOTTOM);pp.bottomMargin=dp(36);cameraFrame.addView(progress,pp);setContentView(cameraFrame);
        preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){ public void onSurfaceTextureAvailable(SurfaceTexture s,int w,int h){openCamera();} public void onSurfaceTextureSizeChanged(SurfaceTexture s,int w,int h){} public boolean onSurfaceTextureDestroyed(SurfaceTexture s){return true;} public void onSurfaceTextureUpdated(SurfaceTexture s){} });
    }
    private void openCamera(){ try {
        CameraManager m=(CameraManager)getSystemService(CAMERA_SERVICE); String id=null; for(String candidate:m.getCameraIdList()){ if(id==null)id=candidate; if(Objects.equals(m.getCameraCharacteristics(candidate).get(CameraCharacteristics.LENS_FACING),CameraCharacteristics.LENS_FACING_FRONT)){id=candidate;break;} } if(id==null)throw new Exception("No camera found");
        CameraCharacteristics ch=m.getCameraCharacteristics(id); Integer sensor=ch.get(CameraCharacteristics.SENSOR_ORIENTATION); int rotation=getWindowManager().getDefaultDisplay().getRotation(); int degrees=rotation==Surface.ROTATION_90?90:rotation==Surface.ROTATION_180?180:rotation==Surface.ROTATION_270?270:0; boolean front=Objects.equals(ch.get(CameraCharacteristics.LENS_FACING),CameraCharacteristics.LENS_FACING_FRONT); orientation=((sensor==null?90:sensor)+(front?degrees:-degrees)+360)%360;
        Size[] sizes=ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP).getOutputSizes(android.graphics.ImageFormat.JPEG); Size size=sizes[0]; for(Size s:sizes) if(s.getWidth()*s.getHeight()<=2000000 && s.getWidth()*s.getHeight()>size.getWidth()*size.getHeight()) size=s; if(size.getWidth()*size.getHeight()>4000000) for(Size s:sizes) if(s.getWidth()*s.getHeight()<=2000000){size=s;break;}
        reader=ImageReader.newInstance(size.getWidth(),size.getHeight(),android.graphics.ImageFormat.JPEG,2); reader.setOnImageAvailableListener(r -> { try(Image image=r.acquireNextImage()){ if(image==null||!capturing)return; ByteBuffer buf=image.getPlanes()[0].getBuffer();byte[] bytes=new byte[buf.remaining()];buf.get(bytes); Bitmap b=decodePhoto(bytes); if(b==null)throw new IOException(); if(retakeIndex>=0){photos.set(retakeIndex,b);retakeIndex=-1;finishPhoto();}else{photos.add(b);if(photos.size()==3)finishPhoto();else beginCountdown(countdownSeconds());} }catch(Exception e){fail("Could not process the photo");} },handler);
        m.openCamera(id,new CameraDevice.StateCallback(){ public void onOpened(CameraDevice c){if(!capturing){c.close();return;}camera=c;createPreview();} public void onDisconnected(CameraDevice c){c.close();if(capturing)fail("Camera disconnected");} public void onError(CameraDevice c,int error){c.close();if(capturing)fail("Could not open camera");} },handler);
    }catch(Exception e){fail("Could not open camera");} }
    private Bitmap decodePhoto(byte[] bytes) throws IOException {Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length);if(b==null)return null;android.media.ExifInterface exif=new android.media.ExifInterface(new ByteArrayInputStream(bytes));int value=exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,android.media.ExifInterface.ORIENTATION_NORMAL);Matrix m=new Matrix();switch(value){case android.media.ExifInterface.ORIENTATION_ROTATE_90:m.postRotate(90);break;case android.media.ExifInterface.ORIENTATION_ROTATE_180:m.postRotate(180);break;case android.media.ExifInterface.ORIENTATION_ROTATE_270:m.postRotate(270);break;case android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL:m.postScale(-1,1);break;case android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL:m.postScale(1,-1);break;case android.media.ExifInterface.ORIENTATION_TRANSPOSE:m.postRotate(90);m.postScale(-1,1);break;case android.media.ExifInterface.ORIENTATION_TRANSVERSE:m.postRotate(270);m.postScale(-1,1);break;default:return b;}return Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);}
    private void createPreview(){try{SurfaceTexture texture=preview.getSurfaceTexture(); texture.setDefaultBufferSize(1280,720); Surface surface=new Surface(texture); camera.createCaptureSession(Arrays.asList(surface,reader.getSurface()),new CameraCaptureSession.StateCallback(){public void onConfigured(CameraCaptureSession s){if(!capturing){s.close();return;} session=s;try{CaptureRequest.Builder b=camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);b.addTarget(surface);s.setRepeatingRequest(b.build(),null,handler);beginCountdown(countdownSeconds());}catch(Exception e){fail("Could not start preview");}} public void onConfigureFailed(CameraCaptureSession s){fail("Could not start preview");}},handler);}catch(Exception e){fail("Could not start preview");}}
    private void beginCountdown(int n){if(!capturing)return;int generation=captureGeneration;countdown.setText(""+n);progress.setText(retakeIndex>=0?"Retaking photo "+(retakeIndex+1):photos.size()==0?"●   ○   ○":photos.size()==1?"●   ●   ○":"●   ●   ●");handler.postDelayed(() -> {if(!capturing||generation!=captureGeneration)return;if(n>1)beginCountdown(n-1);else takePhoto();},1000);}
    private void takePhoto(){try{countdown.setText("✳");cameraFrame.setForeground(new android.graphics.drawable.ColorDrawable(0x99ffffff));handler.postDelayed(()->cameraFrame.setForeground(null),120); CaptureRequest.Builder b=camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);b.addTarget(reader.getSurface());b.set(CaptureRequest.JPEG_ORIENTATION,orientation);session.capture(b.build(),new CameraCaptureSession.CaptureCallback(){@Override public void onCaptureStarted(CameraCaptureSession s,CaptureRequest request,long timestamp,long frameNumber){if(shutterSound!=null)shutterSound.play(MediaActionSound.SHUTTER_CLICK);}},handler);}catch(Exception e){fail("Could not take photo");}}
    private void finishPhoto(){capturing=false;closeCamera();try{Bitmap output=template.copy(Bitmap.Config.ARGB_8888,true);Canvas c=new Canvas(output);Paint p=new Paint(3);for(int i=0;i<3;i++){Bitmap b=photos.get(i);RectF r=slots[i];RectF dst=new RectF(r.left*output.getWidth(),r.top*output.getHeight(),r.right*output.getWidth(),r.bottom*output.getHeight());float border=Math.max(2f,Math.min(dst.width(),dst.height())*.025f);RectF photo=new RectF(dst.left+border,dst.top+border,dst.right-border,dst.bottom-border);p.setColor(Color.WHITE);p.setStyle(Paint.Style.FILL);c.drawRect(dst,p);float scale=Math.max(photo.width()/b.getWidth(),photo.height()/b.getHeight());float w=photo.width()/scale,h=photo.height()/scale;Rect src=new Rect((int)((b.getWidth()-w)/2),(int)((b.getHeight()-h)/2),(int)((b.getWidth()+w)/2),(int)((b.getHeight()+h)/2));c.drawBitmap(b,src,photo,p);}resultImage=output;savedUri=null;showResult();}catch(Exception e){showHome();toast("Could not make your photo strip");}}
    private void showResult(){resultVisible=true;restartResultTimer();root=page();TextView top=label("✳  LITTLE MOMENTS CLUB",12,ACCENT);top.setTypeface(null,1);top.setLetterSpacing(.12f);top.setMinHeight(dp(40));top.setGravity(Gravity.CENTER_VERTICAL);hiddenSettings(top,true);root.addView(top);gap(root,4);TextView title=label("That's a keeper! ✨",30,INK);title.setTypeface(android.graphics.Typeface.create("sans-serif-rounded",1));root.addView(title);gap(root,4);root.addView(label("Your little moments, all together.",15,MUTED));gap(root,14);FrameLayout card=new FrameLayout(this);GradientDrawable backdrop=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xffe8ddff,0xffffe0d7});backdrop.setCornerRadius(dp(28));card.setBackground(backdrop);ImageView image=new ImageView(this);image.setPadding(dp(20),dp(12),dp(20),dp(12));image.setImageBitmap(resultImage);image.setScaleType(ImageView.ScaleType.FIT_CENTER);card.addView(image,new FrameLayout.LayoutParams(-1,-1));root.addView(card,new LinearLayout.LayoutParams(-1,0,1));gap(root,14);LinearLayout actions=new LinearLayout(this);actions.addView(button("↓  Save",true,()->{try{saveResult();toast("Saved to Pictures/Photo Booth");}catch(Exception e){toast("Could not save the image");}}),new LinearLayout.LayoutParams(0,dp(54),1));View space=new View(this);actions.addView(space,new LinearLayout.LayoutParams(dp(10),1));actions.addView(button("↗  Share",false,this::shareResult),new LinearLayout.LayoutParams(0,dp(54),1));root.addView(actions);gap(root,10);LinearLayout more=new LinearLayout(this);more.addView(button("↻  Retake one",false,()->{stopResultTimer();new android.app.AlertDialog.Builder(this).setTitle("Which photo?").setItems(new String[]{"Photo 1 (top)","Photo 2 (middle)","Photo 3 (bottom)"},(dialog,which)->startBooth(which)).setNegativeButton("Cancel",(dialog,which)->showResult()).setOnCancelListener(dialog->showResult()).show();}),new LinearLayout.LayoutParams(0,dp(54),1));View moreSpace=new View(this);more.addView(moreSpace,new LinearLayout.LayoutParams(dp(10),1));more.addView(button("✳  Start over",false,this::requestStart),new LinearLayout.LayoutParams(0,dp(54),1));root.addView(more);}
    private void shareResult(){try{Uri uri=saveResult();Intent send=new Intent(Intent.ACTION_SEND);send.setType("image/png");send.putExtra(Intent.EXTRA_STREAM,uri);send.setClipData(ClipData.newRawUri("Photo booth picture",uri));send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(send,"Share your photo"));}catch(Exception e){toast("Could not share the photo");}}
    private void showEmail(){root=page();TextView back=label("←  BACK TO PHOTO",14,ACCENT);back.setTypeface(null,1);back.setMinHeight(dp(44));back.setGravity(Gravity.CENTER_VERTICAL);back.setOnClickListener(v->showResult());root.addView(back);gap(root,20);TextView title=label("Send a little joy.",30,INK);title.setTypeface(null,1);root.addView(title);gap(root,8);root.addView(label("Enter an email address, then review and send your photo in your email app.",16,MUTED));gap(root,26);TextView caption=label("EMAIL ADDRESS",12,MUTED);caption.setTypeface(null,1);caption.setLetterSpacing(.08f);root.addView(caption);gap(root,8);EditText email=new EditText(this);email.setSingleLine(true);email.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);email.setHint("you@example.com");email.setTextSize(16);email.setPadding(dp(16),0,dp(16),0);email.setBackground(shape(0xfff1e9e3,16));root.addView(email,new LinearLayout.LayoutParams(-1,dp(56)));gap(root,16);addButton(root,button("Continue to email  →",true,()->{String address=email.getText().toString().trim();if(!android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches()){email.setError("Enter a valid email address");return;}try{Uri uri=saveResult();Intent send=new Intent(Intent.ACTION_SEND);send.setType("image/png");send.putExtra(Intent.EXTRA_EMAIL,new String[]{address});send.putExtra(Intent.EXTRA_SUBJECT,"Your photo booth picture");send.putExtra(Intent.EXTRA_TEXT,"A little moment worth keeping!");send.putExtra(Intent.EXTRA_STREAM,uri);send.setClipData(ClipData.newRawUri("Photo booth picture",uri));send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(send,"Choose an email app"));}catch(Exception e){toast("Could not prepare the email");}}));}
    private Uri saveResult() throws IOException {if(savedUri!=null)return savedUri;ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,"PhotoBooth_"+System.currentTimeMillis()+".png");v.put(MediaStore.Images.Media.MIME_TYPE,"image/png");v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/Photo Booth");v.put(MediaStore.Images.Media.IS_PENDING,1);Uri uri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException();try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null||!resultImage.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();}catch(Exception e){getContentResolver().delete(uri,null,null);throw new IOException(e);}v.clear();v.put(MediaStore.Images.Media.IS_PENDING,0);getContentResolver().update(uri,v,null,null);savedUri=uri;return uri;}
    private void fail(String message){if(!capturing)return;if(retakeIndex>=0){capturing=false;closeCamera();retakeIndex=-1;showResult();}else showHome();toast(message);}
    private void closeCamera(){captureGeneration++;if(session!=null){session.close();session=null;}if(camera!=null){camera.close();camera=null;}if(reader!=null){reader.close();reader=null;}}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override protected void onPause(){super.onPause();if(capturing){showHome();toast("Photo session cancelled");}}
    @Override protected void onResume(){super.onResume();if(updater!=null)updater.resume();}
    @Override protected void onDestroy(){stopResultTimer();if(updater!=null)updater.unregister();if(shutterSound!=null){shutterSound.release();shutterSound=null;}super.onDestroy();}
}
