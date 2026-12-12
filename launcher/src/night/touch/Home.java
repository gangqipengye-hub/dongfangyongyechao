package night.touch;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.net.Uri;
import android.os.*;
import android.view.*;
import java.io.*;
import java.util.ArrayList;

/** SDK-only launcher. Draws the owner's title art without a second copy of the game logic. */
public final class Home extends Activity {
    private static final int PICK = 8;
    private SharedPreferences prefs;
    private GameFiles files;
    private Menu menu;
    private SoundPool audio;
    private int move, ok, cancel;
    private boolean busy, launched;
    private String note = "";
    private boolean options;
    private int current, setting, gain;
    private final boolean[] flags = new boolean[TitleLayout.KEYS.length];

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("controls", MODE_PRIVATE);
        files = new GameFiles(this);
        flagsFromPrefs();
        audio = new SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        menu = new Menu();
        setContentView(menu);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,this::back);
        }
        if(files.ready()) loadTitle();
        else message("轻触导入 th08.dat 与 thbgm.dat，也可以选择游戏 ZIP");
    }

    @Override public void onWindowFocusChanged(boolean active) {
        super.onWindowFocusChanged(active);
        if(!active) return;
        Window w = getWindow();
        if(Build.VERSION.SDK_INT>=30) {
            WindowInsetsController controller = w.getInsetsController();
            if(controller!=null) {
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
        } else w.getDecorView().setSystemUiVisibility(0x1706);
    }

    @Override protected void onResume() {
        super.onResume();
        launched = false;
        File last = new File(getFilesDir(),"last_error.txt");
        if(last.isFile() && last.lastModified()>prefs.getLong("error",0)) {
            prefs.edit().putLong("error",last.lastModified()).apply();
            message("启动未完成，请在设置中检查游戏数据");
        }
    }

    @Override protected void onDestroy() {
        audio.release();
        super.onDestroy();
    }

    private void flagsFromPrefs() {
        for(int i=0;i<flags.length;i++) flags[i]=prefs.getBoolean(TitleLayout.KEYS[i],true);
        gain=prefs.getInt("gain",100);
    }

    private void message(String value) {
        note=value;
        menu.invalidate();
    }

    private void sound(int id) {
        if(id!=0) audio.play(id,.65f,.65f,1,0,1f);
    }

    private void loadTitle() {
        busy=true;
        message("正在读取标题画面…");
        new Thread(() -> {
            try {
                File source=files.loadArtwork();
                String[] names={"title00.png","select00.png","layer0.png","layer1.png"};
                Bitmap[] art=new Bitmap[names.length];
                for(int i=0;i<names.length;i++) {
                    art[i]=BitmapFactory.decodeFile(new File(source,names[i]).getPath());
                    if(art[i]==null) throw new IOException("标题数据不完整");
                }
                runOnUiThread(() -> {
                    if(isDestroyed()) return;
                    menu.art=art;
                    move=audio.load(new File(source,"se_select00.wav").getPath(),1);
                    ok=audio.load(new File(source,"se_ok00.wav").getPath(),1);
                    cancel=audio.load(new File(source,"se_cancel00.wav").getPath(),1);
                    busy=false;
                    options=false;
                    message("");
                });
            } catch(Exception | LinkageError ex) {
                runOnUiThread(() -> {
                    if(isDestroyed()) return;
                    busy=false;
                    message("无法读取标题资源，轻触重新选择游戏文件");
                });
            }
        },"title-loader").start();
    }

    @Override public void onBackPressed() { back(); }
    private void back() {
        if(busy) return;
        sound(cancel);
        if(options) { options=false; message(""); }
        else if(menu.art!=null && current!=8) { current=8; message(""); }
        else finish();
    }

    private void select(int index) {
        if(index<0 || busy) return;
        if(index!=(options?setting:current)) sound(move);
        if(options) setting=index;
        else current=index;
        message("");
        menu.setContentDescription(options ? TitleLayout.HELP[setting] : TitleLayout.ROWS[current]);
    }

    private void step(int delta) {
        int n=options?11:9;
        select(((options?setting:current)+delta+n)%n);
    }

    private void activate(float x) {
        if(busy || launched) return;
        if(menu.art==null) { pick(); return; }
        if(!options) {
            if(current==8) { finish(); return; }
            if(current==7) { options=true; setting=0; sound(ok); message(""); return; }
            play(current);
            return;
        }
        if(setting==10) { back(); return; }
        if(setting==9) {
            SharedPreferences.Editor editor=prefs.edit().putInt("gain",100);
            for(String k:TitleLayout.KEYS) editor.putBoolean(k,true);
            editor.apply();
            flagsFromPrefs();
        } else if(setting==8) { pick(); return; }
        else if(setting==7) { play(7); return; }
        else if(setting==0) {
            gain=Math.min(200,Math.max(50,gain+(x<395?-5:5)));
            prefs.edit().putInt("gain",gain).apply();
        } else {
            int i=setting-1;
            flags[i]=x<320?!flags[i]:x<400;
            prefs.edit().putBoolean(TitleLayout.KEYS[i],flags[i]).apply();
        }
        sound(ok);
        message("");
    }

    private void play(int row) {
        try {
            files.save(gain,flags[0],flags[1],flags[2],flags[3],flags[5],flags[4],row);
            sound(ok);
            launched=true;
            startActivity(new Intent(this,Play.class));
        } catch(IOException ex) { message("无法保存游戏设置，请检查剩余空间"); }
    }

    private void pick() {
        Intent open=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        try { startActivityForResult(open,PICK); }
        catch(ActivityNotFoundException ex) { message("请启用系统文件选择器"); }
    }

    @Override protected void onActivityResult(int code,int result,Intent intent) {
        super.onActivityResult(code,result,intent);
        if(code!=PICK || result!=RESULT_OK || intent==null || busy) return;
        ArrayList<Uri> selected=new ArrayList<>();
        ClipData choices=intent.getClipData();
        if(choices!=null) {
            for(int i=0;i<choices.getItemCount();i++) {
                Uri uri=choices.getItemAt(i).getUri();
                if(uri!=null) selected.add(uri);
            }
        } else if(intent.getData()!=null) selected.add(intent.getData());
        busy=true;
        message("正在校验并导入本机数据…");
        new Thread(() -> {
            try {
                files.importFiles(selected);
                runOnUiThread(() -> {
                    if(isDestroyed()) return;
                    busy=false;
                    if(files.ready()) loadTitle();
                    else message("请继续导入 th08.dat");
                });
            } catch(Exception ex) {
                runOnUiThread(() -> {
                    if(isDestroyed()) return;
                    busy=false;
                    message("导入失败，请选择完整的游戏数据或 ZIP");
                });
            }
        },"data-import").start();
    }

    @Override public boolean onKeyDown(int key, KeyEvent event) {
        if(menu.art!=null && !busy) {
            switch(key) {
                case KeyEvent.KEYCODE_DPAD_UP: step(-1); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: step(1); return true;
                case KeyEvent.KEYCODE_DPAD_LEFT: if(options && setting<=6) activate(360); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: if(options && setting<=6) activate(436); return true;
                case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_Z: activate(0); return true;
                case KeyEvent.KEYCODE_X: case KeyEvent.KEYCODE_ESCAPE: back(); return true;
            }
        }
        return super.onKeyDown(key,event);
    }

    private final class Menu extends View implements TitleLayout.Canvas {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final Rect source=new Rect(), target=new Rect();
        private Bitmap[] art;
        private Canvas canvas;
        private float scale=1, left, top, anchor;
        private int down=-1;
        private boolean moved, repositoryDown;

        Menu() {
            super(Home.this);
            setFocusable(true);
            setClickable(true);
            setContentDescription("东方永夜抄");
        }

        @Override protected void onDraw(Canvas c) {
            canvas=c;
            scale=Math.min(getWidth()/640f,getHeight()/480f);
            if(scale<=0) return;
            left=(getWidth()-640*scale)/2;
            top=(getHeight()-480*scale)/2;
            c.drawColor(Color.BLACK);
            int save=c.save();
            c.translate(left,top);
            c.scale(scale,scale);
            if(art==null) {
                text("东方永夜抄",320,198,32,true);
                text(note,320,268,17,true);
                text(TitleLayout.REPO,320,453,13,true);
            } else {
                if(options) TitleLayout.options(this,setting,gain,flags);
                else TitleLayout.title(this,current,flags[5]);
                if(!note.isEmpty()) text(note,320,34,16,true);
            }
            c.restoreToCount(save);
        }

        private void draw(int sheet,int sx,int sy,int w,int h,int x,int y) {
            source.set(sx,sy,sx+w,sy+h);
            target.set(x,y,x+w,y+h);
            paint.setAlpha(255);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawBitmap(art[sheet],source,target,paint);
        }

        @Override public void background(boolean settings) {
            draw(settings?1:0,0,0,640,480,0,0);
        }
        @Override public void logo() { draw(2,0,0,256,480,384,0); }
        @Override public void sprite(int x,int y,int width,int dx,int dy) {
            draw(3,x,y,width,32,dx,dy);
        }
        @Override public void text(String value,int x,int y,int size,boolean lit) {
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(size);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setStrokeWidth(3.2f);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(Color.BLACK);
            float base=y-(paint.ascent()+paint.descent())/2;
            canvas.drawText(value,x,base,paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(lit?0xfff1f7ff:0xffc0bfd0);
            canvas.drawText(value,x,base,paint);
        }

        @Override public boolean performClick() {
            super.performClick();
            activate(0);
            return true;
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if(busy || e.getPointerCount()>1) return true;
            float x=(e.getX()-left)/scale, y=(e.getY()-top)/scale;
            int hit=TitleLayout.hit(options,x,y);
            switch(e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    repositoryDown=TitleLayout.repositoryHit(options,art!=null,x,y);
                    down=hit;
                    anchor=y;
                    moved=false;
                    if(art!=null) select(hit);
                    break;
                case MotionEvent.ACTION_MOVE:
                    if(art==null) break;
                    if(down>=0 && hit>=0) select(hit);
                    else if(down<0 && Math.abs(y-anchor)>=30) {
                        step(y>anchor?1:-1);
                        anchor=y;
                        moved=true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if(repositoryDown && !moved && TitleLayout.repositoryHit(options,art!=null,x,y)) {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://"+TitleLayout.REPO)));
                        } catch(ActivityNotFoundException ex) {
                            message(TitleLayout.REPO);
                        }
                    }
                    else if(repositoryDown || TitleLayout.repositoryHit(options,art!=null,x,y)) break;
                    else if(art==null) pick();
                    else if(down>=0 && hit>=0) { select(hit); activate(x); }
                    else if(down<0 && !moved && !options) performClick();
                    break;
                case MotionEvent.ACTION_CANCEL: moved=true; down=-1; break;
            }
            return true;
        }
    }
}
