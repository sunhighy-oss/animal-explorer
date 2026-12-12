package local.animal.explorer;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;
import java.util.Map;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.io.OutputStream;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.text.InputType;
import android.view.Gravity;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.view.SurfaceView;
import android.view.SurfaceHolder;
import android.widget.FrameLayout;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Small offline animal flow; playback and parent approval patterns adapted from transport. */
public final class MainActivity extends Activity {
    private static final int HOME=0,CARD=1,GAME=2,PARENT=3,PREVIEW=4,REVIEW=5,VIDEO=6,CATEGORY=7,SELECT=8,REST=9,SHELF=10;
    private int page=HOME,index;
    private boolean soundGame,foreground;
    private int shelfMode;
    private String shelfOrder="";
    private LinkedHashSet<String> selectionDraft;
    private ExplorationClock explorationClock;
    private final Handler sessionHandler=new Handler(Looper.getMainLooper());
    private final Runnable sessionTick=new Runnable(){public void run(){
        if(destroyed || !foreground)return;
        trackTime();
        if(library!=null && explorationClock.expired() && childPage())render();
        sessionHandler.postDelayed(this,1000);
    }};
    private static final int EXPORT_SETTINGS=41,IMPORT_SETTINGS=42;
    private byte[] exportSnapshot;

    // -1 all; -2 underground cross-category topic; otherwise catalog category.
    private int browseFilter=-1;
    private boolean galleryPreview;
    private SharedPreferences prefs;
    private MediaLibrary library;
    private ActivityVideoLibrary videos;
    private SurfaceView activityVideo;
    private MediaPlayer activityPlayer;
    private File videoFile;
    private int videoReturn=CARD;
    private final VideoPauseState videoPause=new VideoPauseState();
    private Button pauseVideo;
    private FrameLayout videoFrame;
    private LinearLayout videoBody;
    private Dialog fullscreenVideo;
    private Button fullscreenPause;
    private int inlineVideoPosition;
    private ViewGroup.LayoutParams inlineVideoSize;
    private int orientationBeforeFullscreen=ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
    private AudioManager audio;
    private MediaPlayer player;
    private TextToSpeech tts;
    private boolean ttsReady,muted,focused,soundPlaying,parentUnlocked;
    private volatile boolean destroyed;
    private volatile int playbackToken;
    private File playingFile;
    private TextView status;
    private String hint="点图片来回答";
    private FindAnimalRound round;
    private FindAnimalSequence sequence=new FindAnimalSequence();
    private final Random random=new Random();
    private final HashSet<String> auditioned=new HashSet<>();
    private final HashSet<String> watchedVideos=new HashSet<>();
    private final String sessionId=java.util.UUID.randomUUID().toString();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AudioManager.OnAudioFocusChangeListener focusListener=change->{
        if(change<0) {stopAudio();render();}
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if(state!=null && state.containsKey("video_orientation_before_fullscreen"))
            setRequestedOrientation(state.getInt("video_orientation_before_fullscreen",ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED));
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        prefs=getSharedPreferences("animal_explorer",MODE_PRIVATE);
        audio=(AudioManager)getSystemService(AUDIO_SERVICE);
        muted=prefs.getBoolean("muted",false);
        explorationClock=new ExplorationClock(prefs.getInt("session_limit_minutes",0),prefs.getLong("session_used_ms",0));
        render();
        initOfflineVoice();
        worker.execute(()-> {
            MediaLibrary loaded=new MediaLibrary(getApplicationContext());
            loaded.restoreParentApprovals(prefs.getString("parent_approvals",""));
            ActivityVideoLibrary loadedVideos=new ActivityVideoLibrary(getApplicationContext());
            loadedVideos.restore(prefs.getString("video_approvals",""));
            runOnUiThread(()-> {
                if(destroyed)return;
                library=loaded;
                videos=loadedVideos;
                if(state!=null) {
                    index=state.getInt("animal",0);
                    int savedFilter=state.getInt("browse_filter",-1);
                    browseFilter=savedFilter>=-2 && savedFilter<AnimalCatalog.CATEGORY_IDS.length?savedFilter:-1;
                    int previous=state.getInt("page",HOME);
                    shelfMode=state.getInt("shelf_mode",0);if(shelfMode<0 || shelfMode>2)shelfMode=0;
                    shelfOrder=state.getString("shelf_order","");
                    soundGame=state.getBoolean("sound_game",false);
                    if(previous==SHELF)page=SHELF;
                    if(previous==CARD && valid(index) && childAvailable(index))page=CARD;
                    if(previous==CATEGORY)page=CATEGORY;
                    if(previous==GAME || previous==REVIEW) {
                        round=FindAnimalRound.restore(gamePool(),state.getInt("target",-1),
                            state.getIntArray("choices"),state.getBoolean("solved",false));
                        if(round!=null) {
                            page=GAME;hint=state.getString("hint","点图片来回答");
                            FindAnimalSequence restored=FindAnimalSequence.restore(state.getIntArray("pool"),state.getIntArray("remaining"),round.target);
                            if(restored!=null)sequence=restored;
                            if(previous==REVIEW && round.reviewTarget(childMembers())>=0) {
                                index=round.target;page=REVIEW;
                            }
                        }
                    }
                    // Parent access and audition completion are not restored across recreation.
                }
                render();
            });
        });
    }
    private boolean valid(int id) {return id>=0 && id<AnimalCatalog.IDS.length;}
    private int dp(int n) {return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size) {
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(Color.rgb(40,62,57));
        t.setPadding(dp(6),dp(8),dp(6),dp(8));return t;
    }
    private Button button(String value,Runnable action) {
        Button b=new Button(this);b.setText(value);b.setTextSize(19);b.setAllCaps(false);b.setMinHeight(dp(52));
        b.setOnClickListener(v->action.run());return b;
    }
    private LinearLayout column() {LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);return c;}
    private void navigate(int next) {stopAudio();page=next;render();}
    private void render() {
        if(destroyed)return;
        trackTime();
        if(library!=null && explorationClock.expired() && childPage()) {
            stopAudio();page=REST;galleryPreview=false;parentUnlocked=false;
        }
        // Voice initialization must not replace an actively playing video surface.
        if(page==VIDEO && activityVideo!=null)return;
        if((page==PARENT || page==PREVIEW || page==SELECT) && !parentUnlocked)page=HOME;
        if(galleryPreview && !parentUnlocked) {galleryPreview=false;page=HOME;}
        LinearLayout root=column();root.setBackgroundColor(Color.rgb(246,251,240));
        root.setPadding(dp(12),dp(8),dp(12),dp(8));
        root.setOnApplyWindowInsetsListener((v,insets)-> {
            v.setPadding(dp(12)+insets.getSystemWindowInsetLeft(),dp(8)+insets.getSystemWindowInsetTop(),
                dp(12)+insets.getSystemWindowInsetRight(),dp(8)+insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        Button back=button(page==HOME?"动物大探索":"‹ 返回",()->back());
        header.addView(back,new LinearLayout.LayoutParams(0,-2,1));
        Button adult=button("家长",()->parentGate());adult.setEnabled(library!=null);
        header.addView(adult,new LinearLayout.LayoutParams(dp(88),-2));root.addView(header);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);LinearLayout body=column();scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        status=text(muted?"已静音 · 可以看图和文字":"叫声由你点按播放",17);
        if(library==null)body.addView(text("正在准备动物朋友……",23));
        else if(page==HOME)home(body);
        else if(page==PARENT)parent(body);
        else if(page==CARD || page==PREVIEW || page==REVIEW)card(body);
        else if(page==GAME)game(body);
        else if(page==VIDEO)video(body);
        else if(page==CATEGORY)category(body);
        else if(page==SELECT)selection(body);
        else if(page==REST)rest(body);
        else if(page==SHELF)shelf(body);
        body.addView(status);setContentView(root);root.requestApplyInsets();
    }
    private void home(LinearLayout body) {
        body.addView(text("一起认识动物朋友",26));
        int[] opened=childMembers();
        if(opened.length==0) {
            body.addView(text(library.count()>0?"本次还没有选好动物，请家长调整本次探索范围。":library.preparedCount()==0?"动物图声正在准备中。请家长先查看内容状态。":"图声已准备好，请家长先看图试听，再开放给孩子。",21));
            body.addView(button("请家长来准备",()->parentGate()));
        } else {
            Button browse=button("看动物图卡（"+opened.length+"种）",()-> {
                browseFilter=-1;shelfMode=0;
                String recent=prefs.getString("last_animal","");index=opened[0];
                for(int id:opened)if(AnimalCatalog.IDS[id].equals(recent))index=id;
                navigate(CARD);
            });body.addView(browse);
            Button find=button("两图找动物",()->{soundGame=false;sequence=new FindAnimalSequence();round=null;newRound();});find.setEnabled(opened.length>=2);body.addView(find);
            Button listen=button("听声音找动物",()->{soundGame=true;sequence=new FindAnimalSequence();round=null;newRound();});
            listen.setEnabled(!muted && soundMembers().length>=2);body.addView(listen);
            if(muted)body.addView(text("开启声音后，可以听声音找动物。",18));
            else if(soundMembers().length<2)body.addView(text("本次需要至少两种已开放、叫声不同的动物，才能听声音找动物。",18));
            body.addView(button("收藏的动物（"+ExplorerCollections.ordered(opened,prefs.getString("favorites","")).length+"种）",()->{shelfMode=1;navigate(SHELF);}));
            body.addView(button("最近看过",()->{shelfMode=2;navigate(SHELF);}));
            if(opened.length<2)body.addView(text("再开放一种动物，就能一起找动物啦。",18));
        }
        body.addView(text("按类别认识动物",23));
        categoryTiles(body,false);
        body.addView(text("看一看，听一听，和家长一起说一说。",19));
    }
    private String browseTitle() {
        return shelfMode>0?(shelfMode==1?"收藏的动物":"最近看过"):browseFilter==-2?"地下动物":browseFilter<0?"动物朋友":AnimalCatalog.CATEGORY_NAMES[browseFilter];
    }
    private int[] browsePool() {
        return shelfMode>0?ExplorerCollections.ordered(ExplorerCollections.filter(childMembers(),shelfMode==1,prefs.getString("favorites","")),shelfOrder):
            AnimalGallery.members(browseFilter,childMembers(),null,false);
    }
    private void category(LinearLayout body) {
        boolean adult=galleryPreview && parentUnlocked;
        body.addView(text(browseTitle()+(adult?" · 家长看图试听":""),26));
        if(browseFilter==-2)body.addView(text("这些动物在地下生活、住洞穴，或在幼年阶段生活在土里。",18));
        int[] ids=AnimalGallery.members(browseFilter,childMembers(),adult?library.preparedMembers():null,adult);
        if(ids.length==0)body.addView(text("这一类当前没有可看的动物，请先看看其他分类。",20));
        View[] tiles=new View[ids.length];
        for(int n=0;n<ids.length;n++) {
            final int id=ids[n];
            tiles[n]=pictureTile(id,adult,true,AnimalCatalog.NAMES[id],adult?(library.available(id)?"已开放":"待家长查看"):"点图片认识它",()-> {
                if((adult && !parentUnlocked) || !library.available(id,adult))return;
                index=id;navigate(adult?PREVIEW:CARD);
            });
        }
        tileRows(body,tiles);
    }
    private GradientDrawable tileColor(int color,int stroke) {
        GradientDrawable shape=new GradientDrawable();shape.setColor(color);shape.setCornerRadius(dp(12));
        shape.setStroke(dp(2),stroke);return shape;
    }
    private LinearLayout pictureTile(int cover,boolean preview,boolean enabled,String name,String detail,Runnable action) {
        LinearLayout tile=column();tile.setGravity(Gravity.CENTER_HORIZONTAL);tile.setPadding(dp(6),dp(6),dp(6),dp(6));
        StateListDrawable colors=new StateListDrawable();
        colors.addState(new int[]{android.R.attr.state_pressed},tileColor(Color.rgb(220,239,225),Color.rgb(35,108,94)));
        colors.addState(new int[]{android.R.attr.state_focused},tileColor(Color.rgb(220,239,225),Color.rgb(35,108,94)));
        colors.addState(new int[]{},tileColor(Color.rgb(255,253,247),Color.rgb(219,230,211)));tile.setBackground(colors);
        AnimalView image=new AnimalView(this,true);
        boolean showPhoto=preview || page==SELECT && parentUnlocked || childAvailable(cover);
        image.show(cover,showPhoto && library.available(cover,preview),library.assetPath(cover,preview,"photo"),showPhoto && !preview && library.available(cover,true));
        if(!showPhoto)image.setVisibility(View.INVISIBLE);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(image,new LinearLayout.LayoutParams(-1,dp(112)));
        TextView label=text(name,21);label.setGravity(Gravity.CENTER);label.setMinHeight(dp(48));
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);tile.addView(label,new LinearLayout.LayoutParams(-1,-2));
        TextView note=text(detail,16);note.setGravity(Gravity.CENTER);note.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(note,new LinearLayout.LayoutParams(-1,-2));
        tile.setContentDescription(name+"，"+detail);tile.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        tile.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host,AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName(Button.class.getName());
            }
        });
        tile.setOnClickListener(v->action.run());tile.setEnabled(enabled);tile.setFocusable(enabled);tile.setAlpha(enabled?1f:0.65f);
        return tile;
    }
    private void tileRows(LinearLayout body,View[] tiles) {
        int columns=AnimalGallery.columns(getResources().getConfiguration().screenWidthDp);
        for(int start=0;start<tiles.length;start+=columns) {
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.TOP);
            for(int x=0;x<columns;x++) {
                View tile=start+x<tiles.length?tiles[start+x]:new View(this);
                LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-2,1);cell.setMargins(dp(4),dp(4),dp(4),dp(4));row.addView(tile,cell);
            }
            body.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
    }
    private void categoryTiles(LinearLayout body,boolean adult) {
        int[] opened=childMembers(),prepared=adult?library.preparedMembers():null;
        View[] tiles=new View[AnimalCatalog.CATEGORY_IDS.length+1];
        for(int n=0;n<tiles.length;n++) {
            final int filter=n==AnimalCatalog.CATEGORY_IDS.length?-2:n;
            int[] ids=AnimalGallery.members(filter,opened,prepared,adult);
            int total=filter==-2?10:AnimalCatalog.members(filter).length;
            int cover=ids.length>0?ids[0]:filter==-2?undergroundCover():AnimalCatalog.members(filter)[0];
            String name=filter==-2?"地下动物专题":AnimalCatalog.CATEGORY_NAMES[filter];
            String detail=adult?"已准备 "+ids.length+"/"+total+"种":"本次可看 "+ids.length+"/"+total+"种";
            tiles[n]=pictureTile(cover,adult,ids.length>0,name,detail,()-> {
                if(adult && !parentUnlocked)return;
                shelfMode=0;galleryPreview=adult;browseFilter=filter;navigate(CATEGORY);
            });
        }
        tileRows(body,tiles);
    }
    private int undergroundCover() {
        for(int i=0;i<AnimalCatalog.IDS.length;i++)if(AnimalCatalog.UNDERGROUND[i])return i;
        return 0;
    }
    private AnimalView photo(int id,boolean preview,int height) {
        AnimalView view=new AnimalView(this);view.show(id,library.available(id,preview),library.assetPath(id,preview,"photo"));
        view.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(height)));return view;
    }
    private void card(LinearLayout body) {
        boolean preview=page==PREVIEW;
        boolean review=page==REVIEW;
        if(review && (round==null || round.reviewTarget(childMembers())!=index)) {navigate(HOME);return;}
        if(!valid(index) || !(preview?library.available(index,true):childAvailable(index))) {page=preview?PARENT:HOME;render();return;}
        if(page==CARD || page==REVIEW) {
            String recent=ExplorerCollections.visit(prefs.getString("recent_animals",""),AnimalCatalog.IDS[index]);
            if(!recent.equals(prefs.getString("recent_animals","")) || !AnimalCatalog.IDS[index].equals(prefs.getString("last_animal","")))
                prefs.edit().putString("last_animal",AnimalCatalog.IDS[index]).putString("recent_animals",recent).apply();
        }
        if(page==CARD)body.addView(text(browseTitle(),18));
        if(review)body.addView(text("找到了！一起认识它。",22));
        body.addView(text(AnimalCatalog.NAMES[index]+(preview?" · 家长看图试听":""),27));
        AnimalView picture=photo(index,preview,240);picture.setOnClickListener(v->speak(AnimalCatalog.NAMES[index]));
        picture.setFocusable(true);body.addView(picture);
        if(preview || prefs.getBoolean("descriptions_enabled",false)) {
            if(preview)body.addView(text("简短介绍 · 家长预览",18));
            body.addView(text(AnimalCatalog.DESCRIPTIONS[index],21));
            Button description=button(ttsReady?"听介绍":"读介绍 · 家长陪读",()->speak(AnimalCatalog.DESCRIPTIONS[index]));
            description.setEnabled(!muted);body.addView(description);
        }
        body.addView(button(ttsReady?"听名称":"看名称 · 家长陪读",()->speak(AnimalCatalog.NAMES[index])));
        if(library.hasSound(index,preview)) {
            Button call=button(soundPlaying?"停止叫声":"听叫声 · "+library.soundLabel(index,preview),()->playCall());
            call.setEnabled(!muted);body.addView(call);
        } else body.addView(text("一起观察它的样子。",18));
        int videoEntry=VideoEntryState.action(videos!=null && videos.prepared(index),
            videos!=null && videos.available(index),preview && parentUnlocked);
        if(videoEntry==VideoEntryState.PLAY)
            body.addView(button("看活动短视频",()->openVideo()));
        else if(videoEntry==VideoEntryState.PARENT_PREVIEW) {
            final int chosen=index;
            body.addView(button("看活动短视频 · 待家长确认",()->parentGate(()-> {
                if(library!=null && videos!=null && library.available(chosen,true) && videos.prepared(chosen)) {
                    index=chosen;navigate(PREVIEW);
                } else navigate(PARENT);
            })));
        }
        if(!preview) {
            final String animalId=AnimalCatalog.IDS[index];
            boolean favorite=ExplorerCollections.ids(prefs.getString("favorites","")).contains(animalId);
            body.addView(button(favorite?"已收藏 · 点按取消":"收藏这只动物",()-> {
                prefs.edit().putString("favorites",ExplorerCollections.toggle(prefs.getString("favorites",""),animalId)).apply();render();
            }));
        }
        if(preview) {
            final int chosen=index;
            if(library.available(index)) {
                body.addView(button("撤回这张图卡的开放",()-> {
                    stopAudio();library.revokeCandidate(chosen);saveApprovals();render();
                }));
            } else {
                Button approve=button("确认适合孩子，开放这张图卡",()-> {
                    if(library.hasSound(chosen,true) && !auditioned.contains(library.previewKey(chosen)))return;
                    stopAudio();library.approveCandidate(chosen);saveApprovals();render();
                });
                approve.setEnabled(!library.hasSound(index,true) || auditioned.contains(library.previewKey(index)));body.addView(approve);
                if(!approve.isEnabled())body.addView(text("请看清照片，并听完一次叫声后再确认。",18));
            }
            body.addView(button("查看素材来源",()->credits()));
            if(videos!=null && videos.prepared(index)) {
                if(!videos.available(index))body.addView(text(!videos.hasAudio(index)?"这段视频无声，请完整观看画面并确认适合孩子。":(muted?"请回到家长页开启声音，再完整观看视频。":"请完整观看，并确认声音来自现场，没有配乐或解说后再开放。"),18));
                if(videos.available(index))body.addView(button("撤回这段视频的开放",()-> {
                    videos.revoke(chosen);saveVideoApprovals();render();
                }));
                else {
                    Button approveVideo=button("确认活动视频适合孩子并开放",()-> {
                        if(!watchedVideos.contains(videos.key(chosen)))return;
                        videos.approve(chosen);saveVideoApprovals();render();
                    });
                    approveVideo.setEnabled(watchedVideos.contains(videos.key(index)));body.addView(approveVideo);
                    if(!approveVideo.isEnabled())body.addView(text("请完整看过一次活动视频后再确认。",18));
                }
            }
        } else if(review) {
            body.addView(button("返回刚才的题目",()->returnToRound()));
            body.addView(button("下一题",()->newRound()));
        } else {
            body.addView(button("按图片选动物",()-> {
                if(shelfMode>0){navigate(SHELF);return;}
                galleryPreview=false;if(browseFilter==-1)browseFilter=AnimalCatalog.category(index);navigate(CATEGORY);
            }));
            LinearLayout navigation=new LinearLayout(this);
            navigation.addView(button("上一个",()->move(-1)),new LinearLayout.LayoutParams(0,-2,1));
            navigation.addView(button("下一个",()->move(1)),new LinearLayout.LayoutParams(0,-2,1));body.addView(navigation);
        }
    }
    private void saveApprovals() {prefs.edit().putString("parent_approvals",library.parentApprovalKeys()).apply();}
    private void saveVideoApprovals() {prefs.edit().putString("video_approvals",videos.saved()).apply();}
    private void openVideo() {
        boolean preview=page==PREVIEW && parentUnlocked;
        if(videos==null || !library.available(index,preview) || !(preview?videos.prepared(index):videos.available(index)))return;
        stopAudio();if(videos.hasAudio(index) && !muted && !focus())return;
        videoReturn=page;page=VIDEO;render();if(page!=VIDEO)return;
        final int token=playbackToken,chosen=index;
        final String key=videos.key(chosen);
        videoPause.begin();
        worker.execute(()-> {
            File clip=new File(getCacheDir(),"activity-"+sessionId+"-"+token+".mp4");
            try {
                try(InputStream in=getAssets().open(videos.path(chosen));FileOutputStream out=new FileOutputStream(clip)) {
                    byte[] bytes=new byte[8192];int n;
                    while((n=in.read(bytes))!=-1) {
                        if(destroyed || token!=playbackToken || Thread.currentThread().isInterrupted())throw new java.io.IOException("Cancelled");
                        out.write(bytes,0,n);
                    }
                }
                runOnUiThread(()-> {
                    if(destroyed || token!=playbackToken || activityVideo==null){clip.delete();return;}
                    videoFile=clip;
                    prepareActivityVideo(token,chosen,preview,key);
                });
            } catch(Exception error) {
                clip.delete();runOnUiThread(()->{if(!destroyed && token==playbackToken){stopAudio();render();status.setText("视频暂不可用，请再点一次");}});
            }
        });
    }
    private void video(LinearLayout body) {
        body.addView(text(AnimalCatalog.NAMES[index]+" · 看活动",27));
        activityVideo=new SurfaceView(this);activityVideo.setContentDescription(AnimalCatalog.NAMES[index]+"真实活动视频");
        FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.BLACK);
        videoFrame=frame;videoBody=body;
        final SurfaceView surface=activityVideo;
        final int token=playbackToken,chosen=index;
        final boolean preview=videoReturn==PREVIEW && parentUnlocked;
        final String key=videos.key(chosen);
        frame.addView(surface,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        GestureDetector gestures=new GestureDetector(this,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent event) {return true;}
            @Override public boolean onDoubleTap(MotionEvent event) {
                if(page==VIDEO && activityVideo==surface)toggleVideoFullscreen();
                return true;
            }
        });
        View.OnTouchListener doubleTap=(v,event)-> {
            boolean handled=gestures.onTouchEvent(event);
            if(event.getActionMasked()==MotionEvent.ACTION_UP)v.performClick();
            return handled;
        };
        surface.setOnTouchListener(doubleTap);frame.setOnTouchListener(doubleTap);
        frame.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)-> {
            int width=r-l,height=b-t;
            if(width<=0 || height<=0)return;
            int fitWidth=Math.min(width,height*16/9),fitHeight=fitWidth*9/16;
            android.view.ViewGroup.LayoutParams size=surface.getLayoutParams();
            if(size.width!=fitWidth || size.height!=fitHeight)
                surface.setLayoutParams(new FrameLayout.LayoutParams(fitWidth,fitHeight,Gravity.CENTER));
        });
        surface.getHolder().addCallback(new SurfaceHolder.Callback(){
            @Override public void surfaceCreated(SurfaceHolder holder) {
                if(activityVideo!=surface || page!=VIDEO || token!=playbackToken)return;
                if(activityPlayer!=null)activityPlayer.setDisplay(holder);
                else prepareActivityVideo(token,chosen,preview,key);
            }
            @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height) {}
            @Override public void surfaceDestroyed(SurfaceHolder holder) {
                // Moving between the page and fullscreen recreates the surface,
                // but keeps the same player, position, preparation and pause state.
                if(activityVideo==surface && activityPlayer!=null)activityPlayer.setDisplay(null);
            }
        });
        body.addView(frame,new LinearLayout.LayoutParams(-1,dp(240)));
        body.addView(text(videos.action(index)+" · "+videos.audioLabel(index)+(muted?" · 家长已静音":""),20));
        body.addView(button("全屏观看 · 也可双击视频",()->toggleVideoFullscreen()));
        pauseVideo=button("正在准备……",()->toggleVideoPause());
        pauseVideo.setEnabled(false);body.addView(pauseVideo);
        body.addView(button("停止视频，返回图卡",()->navigate(videoReturn)));
    }
    private void toggleVideoPause() {
        if(activityPlayer==null || !videoPause.canToggle())return;
        try {
            if(videoPause.isPaused()){
                if(videos.hasAudio(index) && !muted && !focused && !focus())return;
                activityPlayer.start();videoPause.resume();
            } else {
                activityPlayer.pause();videoPause.pause();
                if(focused){focused=false;audio.abandonAudioFocus(focusListener);}
            }
            updateVideoPause();
        } catch(RuntimeException error){stopAudio();render();status.setText("请重新点按播放视频");}
    }
    @SuppressWarnings("deprecation") private void toggleVideoFullscreen() {
        if(page!=VIDEO || activityVideo==null || videoFrame==null || videoBody==null)return;
        if(fullscreenVideo!=null){closeVideoFullscreen(true);return;}
        inlineVideoPosition=videoBody.indexOfChild(videoFrame);
        if(inlineVideoPosition<0)return;
        inlineVideoSize=videoFrame.getLayoutParams();
        orientationBeforeFullscreen=getRequestedOrientation();
        Dialog dialog=new Dialog(this,android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dialog.setVolumeControlStream(AudioManager.STREAM_MUSIC);
        FrameLayout screen=new FrameLayout(this);screen.setBackgroundColor(Color.BLACK);
        fullscreenVideo=dialog;
        videoBody.removeView(videoFrame);
        screen.addView(videoFrame,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout controls=new LinearLayout(this);controls.setPadding(dp(8),dp(8),dp(8),dp(8));
        fullscreenPause=button("正在准备……",()->toggleVideoPause());
        controls.addView(fullscreenPause);
        controls.addView(button("退出全屏",()->closeVideoFullscreen(true)));
        screen.addView(controls,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.END));
        dialog.setContentView(screen);
        dialog.setOnDismissListener(ignored->{if(fullscreenVideo==dialog)closeVideoFullscreen(true);});
        dialog.show();
        Window window=dialog.getWindow();
        if(window!=null){
            window.setLayout(-1,-1);
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                |View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        updateVideoPause();
    }
    private void closeVideoFullscreen(boolean restorePage) {
        Dialog dialog=fullscreenVideo;if(dialog==null)return;
        fullscreenVideo=null;fullscreenPause=null;dialog.setOnDismissListener(null);
        if(restorePage && page==VIDEO && videoFrame!=null && videoBody!=null){
            ViewGroup parent=(ViewGroup)videoFrame.getParent();
            if(parent!=null)parent.removeView(videoFrame);
            videoBody.addView(videoFrame,Math.min(inlineVideoPosition,videoBody.getChildCount()),inlineVideoSize);
        }
        dialog.dismiss();
        if(getRequestedOrientation()!=orientationBeforeFullscreen)
            setRequestedOrientation(orientationBeforeFullscreen);
    }
    @SuppressWarnings("deprecation") private void prepareActivityVideo(int token,int chosen,boolean preview,String key) {
        if(destroyed || token!=playbackToken || page!=VIDEO || activityPlayer!=null || videoFile==null || activityVideo==null
                || !activityVideo.getHolder().getSurface().isValid())return;
        try {
            MediaPlayer mp=new MediaPlayer();activityPlayer=mp;
            mp.setAudioStreamType(AudioManager.STREAM_MUSIC);mp.setDataSource(videoFile.getAbsolutePath());mp.setDisplay(activityVideo.getHolder());
            mp.setOnPreparedListener(ready->{
                if(destroyed || token!=playbackToken || activityPlayer!=ready)return;
                try {
                    float volume=muted?0f:1f;ready.setVolume(volume,volume);ready.setLooping(false);
                    if(videoPause.prepared()){ready.start();updateVideoPause();status.setText(videos.action(chosen)+" · "+videos.audioLabel(chosen)+(muted?" · 已静音":""));}
                } catch(RuntimeException error){stopAudio();render();status.setText("视频暂不可用，请再点一次");}
            });
            mp.setOnCompletionListener(done->{
                if(destroyed || token!=playbackToken || activityPlayer!=done)return;
                if(VideoPreviewRules.canCompleteReview(preview,parentUnlocked,videos.hasAudio(chosen),muted))watchedVideos.add(key);
                stopAudio();render();
            });
            mp.setOnErrorListener((failed,what,extra)-> {
                if(!destroyed && token==playbackToken && activityPlayer==failed){stopAudio();render();status.setText("视频暂不可用，请再点一次");}
                return true;
            });
            mp.prepareAsync();
        } catch(Exception error){stopAudio();render();status.setText("视频暂不可用，请再点一次");}
    }
    private void updateVideoPause() {
        for(Button button:new Button[]{pauseVideo,fullscreenPause}) {
            if(button==null)continue;
            button.setEnabled(videoPause.canToggle());
            button.setText(!videoPause.canToggle()?"正在准备……":videoPause.isPaused()?"继续播放":"暂停视频");
        }
    }
    private void move(int delta) {
        int[] ids=browsePool();if(ids.length==0){navigate(HOME);return;}
        int position=0;for(int i=0;i<ids.length;i++)if(ids[i]==index)position=i;
        index=ids[(position+delta+ids.length)%ids.length];navigate(CARD);
    }
    private void newRound() {
        stopAudio();int[] pool=gamePool();int target=sequence.next(pool,round==null?-1:round.target,random);
        round=FindAnimalRound.forTarget(pool,target,random);
        if(round==null){navigate(HOME);return;}hint="点图片来回答";page=GAME;render();
        if(page!=GAME)return;
        if(soundGame)playAnimalCall(round.target,false);else speak("找一找，"+AnimalCatalog.NAMES[round.target]+"在哪里？");
    }
    private void game(LinearLayout body) {
        if(round==null || FindAnimalRound.restore(gamePool(),round.target,round.choices(),round.solved())==null){page=HOME;render();return;}
        body.addView(text(soundGame?"听一听，是哪种动物？":"找一找，"+AnimalCatalog.NAMES[round.target]+"在哪里？",25));
        Button prompt=button(soundGame?(soundPlaying?"停止叫声":"再听一次叫声"):ttsReady?"再听题目":"看题目 · 家长陪读",()-> {
            if(soundGame)playAnimalCall(round.target,false);else speak("找一找，"+AnimalCatalog.NAMES[round.target]+"在哪里？");
        });prompt.setEnabled(!soundGame || !muted);body.addView(prompt);
        boolean wide=getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout choices=new LinearLayout(this);choices.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        for(int id:round.choices()) {
            AnimalView choice=photo(id,false,wide?170:180);
            choice.setContentDescription("点击图片选择："+AnimalCatalog.NAMES[id]);choice.setFocusable(true);
            choice.setAccessibilityDelegate(new View.AccessibilityDelegate(){
                @Override public void onInitializeAccessibilityNodeInfo(View host,AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName(Button.class.getName());
                }
            });
            choice.setEnabled(!round.solved());choice.setOnClickListener(v-> {
                if(round.solved())return;stopAudio();
                hint=round.answer(id)?"找到了！想继续时，点下一题。":"再看看，也可以再听一次题目。";render();
                if(round.solved())speak("找到了");
            });
            if(wide)choices.addView(choice,new LinearLayout.LayoutParams(0,dp(170),1));else choices.addView(choice);
        }
        body.addView(choices);body.addView(text(hint,21));
        if(round.solved())body.addView(button("看看它 · 听叫声",()->openFoundReview()));
        Button next=button("下一题",()->newRound());next.setEnabled(round.solved());body.addView(next);
    }
    private void openFoundReview() {
        int target=round==null?-1:round.reviewTarget(childMembers());
        if(target<0){navigate(HOME);return;}
        index=target;navigate(REVIEW);
    }
    private void returnToRound() {
        FindAnimalRound restored=round==null?null:FindAnimalRound.restore(gamePool(),round.target,round.choices(),round.solved());
        if(restored==null){navigate(HOME);return;}
        round=restored;navigate(GAME);
    }
    private void parentGate() {
        parentGate(()->navigate(PARENT));
    }
    private void parentGate(Runnable entered) {
        galleryPreview=false;
        stopAudio();render();if(parentUnlocked){entered.run();return;}
        int a=5+random.nextInt(5),b=3+random.nextInt(6);
        EditText answer=new EditText(this);answer.setInputType(InputType.TYPE_CLASS_NUMBER);answer.setHint("请输入答案");
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("请家长回答："+a+" + "+b+" = ?").setView(answer)
            .setNegativeButton("返回",null).setPositiveButton("进入",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v-> {
            if(answer.getText().toString().trim().equals(Integer.toString(a+b))) {dialog.dismiss();parentUnlocked=true;entered.run();}
            else answer.setError("请家长再算一算");
        }));dialog.show();
    }
    private void parent(LinearLayout body) {
        body.addView(text("家长陪伴",26));
        body.addView(button("本次探索动物（"+childMembers().length+"种）",()-> {
            selectionDraft=ExplorerCollections.ids(prefs.getBoolean("session_selection_enabled",false)?prefs.getString("session_animals",""):allOpenedIds());navigate(SELECT);
        }));
        int limit=prefs.getInt("session_limit_minutes",0);
        body.addView(button("每次时长："+(limit==0?"不限制":limit+"分钟"),()->chooseLimit()));
        body.addView(button("开始新一轮探索 · 重新计时",()-> {
            explorationClock.restart();prefs.edit().putLong("session_used_ms",0).apply();backHome();
        }));
        body.addView(button("导出设置备份",()->exportSettings()));
        body.addView(button("从备份恢复设置",()->importSettings()));
        body.addView(text("备份包含开放记录、本次动物、收藏、最近看过和家长设置，不含图片或视频。恢复后重新计时，素材变化的开放记录不会生效。",17));
        int total=AnimalCatalog.IDS.length;
        body.addView(text("图卡已准备 "+library.preparedCount()+"/"+total+"种 · 已开放 "+library.count()+"/"+total+"种",20));
        body.addView(text("活动视频已准备 "+(videos==null?0:videos.count())+"段",18));
        body.addView(button(muted?"开启声音":"静音看图",()-> {
            stopAudio();muted=!muted;prefs.edit().putBoolean("muted",muted).apply();render();
        }));
        boolean descriptions=prefs.getBoolean("descriptions_enabled",false);
        body.addView(button(descriptions?"简短介绍：已开启 · 点按关闭":"简短介绍：已关闭 · 点按开启",()-> {
            stopAudio();prefs.edit().putBoolean("descriptions_enabled",!prefs.getBoolean("descriptions_enabled",false)).apply();render();
        }));
        body.addView(text("介绍默认关闭。开启后，孩子图卡显示不超过50字的介绍，可点按朗读；不会自动播放。",18));
        body.addView(text("逐张看图，有叫声时听完叫声后确认开放；视频单独观看确认。",18));
        body.addView(text("按分类选图片查看",23));categoryTiles(body,true);
        body.addView(button("素材来源与授权",()->credits()));
        body.addView(button("版本与内容状态",()->new AlertDialog.Builder(this).setTitle("版本与内容状态")
            .setMessage("动物大探索 "+version()+"\nAndroid "+android.os.Build.VERSION.RELEASE+" / API "+android.os.Build.VERSION.SDK_INT+
                "\n设备："+android.os.Build.MODEL+"\n图卡准备："+library.preparedCount()+"/"+total+"\n儿童开放："+library.count()+
                "/"+total+"\n活动视频："+(videos==null?0:videos.count())+"/"+total+"\n名称："+(ttsReady?"系统离线普通话":"家长文字陪读")+"\n叫声不自动播放，图卡名称由点按触发。")
            .setPositiveButton("返回",null).show()));
        body.addView(button("回到孩子首页",()->backHome()));
    }
    private int[] childMembers() {
        return library==null?new int[0]:ExplorerCollections.filter(library.openedMembers(),prefs.getBoolean("session_selection_enabled",false),prefs.getString("session_animals",""));
    }
    private boolean childAvailable(int id) {for(int opened:childMembers())if(opened==id)return true;return false;}
    private int[] soundMembers() {
        String[] hashes=new String[AnimalCatalog.IDS.length];
        for(int id:childMembers())if(library.hasSound(id,false))hashes[id]=library.soundKey(id);
        return ExplorerCollections.soundPool(childMembers(),hashes);
    }
    private int[] gamePool() {return soundGame?soundMembers():childMembers();}
    private String allOpenedIds() {
        LinkedHashSet<String> all=new LinkedHashSet<>();for(int id:library.openedMembers())all.add(AnimalCatalog.IDS[id]);return ExplorerCollections.saved(all);
    }
    private void selection(LinearLayout body) {
        if(selectionDraft==null)selectionDraft=ExplorerCollections.ids(allOpenedIds());
        selectionDraft.retainAll(ExplorerCollections.ids(allOpenedIds()));
        body.addView(text("选择本次探索的动物",25));
        body.addView(text("只从已开放图卡中选择。点图片勾选或取消；保存后，分类和找动物玩法使用同一范围。",18));
        body.addView(button("保存本次选择（"+selectionDraft.size()+"种）",()-> {
            prefs.edit().putBoolean("session_selection_enabled",true).putString("session_animals",ExplorerCollections.saved(selectionDraft)).apply();
            round=null;sequence=new FindAnimalSequence();shelfMode=0;navigate(PARENT);
        }));
        body.addView(button("使用全部已开放动物",()-> {
            prefs.edit().putBoolean("session_selection_enabled",false).apply();round=null;sequence=new FindAnimalSequence();shelfMode=0;navigate(PARENT);
        }));
        body.addView(button("清空勾选",()->{selectionDraft.clear();render();}));
        int[] opened=library.openedMembers();View[] tiles=new View[opened.length];
        for(int n=0;n<opened.length;n++) {
            final int id=opened[n];boolean chosen=selectionDraft.contains(AnimalCatalog.IDS[id]);
            tiles[n]=pictureTile(id,false,true,AnimalCatalog.NAMES[id],chosen?"已选 ✓ · 点按取消":"未选 · 点按选择",()-> {
                if(!parentUnlocked)return;String key=AnimalCatalog.IDS[id];if(!selectionDraft.remove(key))selectionDraft.add(key);render();
            });
        }
        if(opened.length==0)body.addView(text("请先在家长页开放图卡。",20));tileRows(body,tiles);
    }
    private void shelf(LinearLayout body) {
        body.addView(text(shelfMode==1?"收藏的动物":"最近看过",26));
        int[] ids=ExplorerCollections.ordered(childMembers(),prefs.getString(shelfMode==1?"favorites":"recent_animals",""));
        LinkedHashSet<String> order=new LinkedHashSet<>();for(int id:ids)order.add(AnimalCatalog.IDS[id]);shelfOrder=ExplorerCollections.saved(order);
        if(ids.length==0)body.addView(text(shelfMode==1?"在动物图卡上点“收藏这只动物”，就能在这里看到它。":"看过的动物会出现在这里，最多保留10种。",20));
        body.addView(text("这里仅显示家长已开放、且在本次探索范围内的动物。",17));
        View[] tiles=new View[ids.length];for(int n=0;n<ids.length;n++) {
            final int id=ids[n];tiles[n]=pictureTile(id,false,true,AnimalCatalog.NAMES[id],"点图片认识它",()->{index=id;browseFilter=-1;navigate(CARD);});
        }tileRows(body,tiles);
    }
    private boolean childPage() {
        return page==HOME || page==CARD || page==GAME || page==REVIEW || page==SHELF ||
            page==CATEGORY && !galleryPreview || page==VIDEO && videoReturn!=PREVIEW;
    }
    private void trackTime() {
        if(explorationClock==null || prefs==null)return;
        explorationClock.update(SystemClock.elapsedRealtime(),foreground && library!=null && childPage());
        if(prefs.getLong("session_used_ms",0)!=explorationClock.used())prefs.edit().putLong("session_used_ms",explorationClock.used()).apply();
    }
    private void chooseLimit() {
        if(!parentUnlocked)return;
        final int[] minutes={0,5,10,15,30};String[] labels={"不限制","5分钟","10分钟","15分钟","30分钟"};
        new AlertDialog.Builder(this).setTitle("每次探索时长 · 修改后重新计时").setItems(labels,(dialog,which)-> {
            if(!parentUnlocked)return;int value=minutes[which];
            prefs.edit().putInt("session_limit_minutes",value).putLong("session_used_ms",0).apply();explorationClock.configure(value,0);render();
        }).setNegativeButton("取消",null).show();
    }
    private void rest(LinearLayout body) {
        body.addView(text("一起休息一下吧",28));
        body.addView(text("本次探索时间到了。放下手机，和家长看看身边的动物，或活动一下身体。",23));
        body.addView(button("请家长开始新一轮",()->parentGate()));
    }
    private void notice(String value) {if(!destroyed)Toast.makeText(this,value,Toast.LENGTH_LONG).show();}
    private Map<String,String> settingsSnapshot() {
        Map<String,String> values=new HashMap<>();
        for(String key:SettingsBackup.STRINGS)values.put(key,prefs.getString(key,""));
        for(String key:SettingsBackup.FLAGS)values.put(key,Boolean.toString(prefs.getBoolean(key,false)));
        values.put(SettingsBackup.LIMIT,Integer.toString(prefs.getInt(SettingsBackup.LIMIT,0)));return values;
    }
    private void exportSettings() {
        if(!parentUnlocked)return;
        try {
            exportSnapshot=SettingsBackup.encode(settingsSnapshot());
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain");
            intent.putExtra(Intent.EXTRA_TITLE,"动物探索设置备份.txt");startActivityForResult(intent,EXPORT_SETTINGS);
        }catch(Exception error){exportSnapshot=null;notice("无法打开备份保存位置，请确认手机有文件管理器。");}
    }
    private void importSettings() {
        if(!parentUnlocked)return;
        try {startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain"),IMPORT_SETTINGS);}
        catch(Exception error){notice("无法打开备份文件，请确认手机有文件管理器。");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request!=EXPORT_SETTINGS && request!=IMPORT_SETTINGS)return;
        if(result!=RESULT_OK || data==null || data.getData()==null){exportSnapshot=null;notice("已取消，原设置保留。");return;}
        final Uri uri=data.getData();final byte[] snapshot=exportSnapshot;exportSnapshot=null;
        if(request==EXPORT_SETTINGS) {
            if(snapshot==null){notice("本次备份已中断，请重新导出，原设置保留。");return;}
            parentGate(()->worker.execute(()-> {
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")) {
                    if(out==null)throw new java.io.IOException("no output");out.write(snapshot);
                    runOnUiThread(()->notice("设置备份已保存。换手机后先安装App，再导入此文件。"));
                }catch(Exception error){runOnUiThread(()->notice("备份保存失败，请重新选择位置。"));}
            }));
        } else {
            worker.execute(()-> {
                try(InputStream in=getContentResolver().openInputStream(uri)) {
                    if(in==null)throw new java.io.IOException("no input");
                    final Map<String,String> values=SettingsBackup.decode(in);
                    runOnUiThread(()->{if(!destroyed)parentGate(()->confirmRestore(values));});
                }catch(Exception error){runOnUiThread(()->notice("备份无法读取或内容无效，原设置保留。"));}
            });
        }
    }
    private void confirmRestore(Map<String,String> values) {
        if(!parentUnlocked)return;
        new AlertDialog.Builder(this).setTitle("恢复家长设置？")
            .setMessage("将替换本机开放记录、探索范围、收藏、最近看过和家长设置，并重新计时。仅与当前素材完全匹配的开放记录生效；图片和视频不会被导入。")
            .setNegativeButton("取消",null).setPositiveButton("确认恢复",(dialog,which)-> {
                if(!parentUnlocked)return;stopAudio();
                Map<String,String> previous=settingsSnapshot();long previousUsed=prefs.getLong("session_used_ms",0);
                SharedPreferences.Editor edit=prefs.edit();
                for(String key:SettingsBackup.STRINGS)edit.putString(key,values.get(key));
                for(String key:SettingsBackup.FLAGS)edit.putBoolean(key,Boolean.parseBoolean(values.get(key)));
                int minutes=Integer.parseInt(values.get(SettingsBackup.LIMIT));edit.putInt(SettingsBackup.LIMIT,minutes).putLong("session_used_ms",0);
                if(!edit.commit()) {
                    SharedPreferences.Editor rollback=prefs.edit();
                    for(String key:SettingsBackup.STRINGS)rollback.putString(key,previous.get(key));
                    for(String key:SettingsBackup.FLAGS)rollback.putBoolean(key,Boolean.parseBoolean(previous.get(key)));
                    rollback.putInt(SettingsBackup.LIMIT,Integer.parseInt(previous.get(SettingsBackup.LIMIT))).putLong("session_used_ms",previousUsed).commit();
                    notice("恢复保存失败，已保留原设置，请检查存储空间后重试。");return;
                }
                library.restoreParentApprovals(values.get("parent_approvals"));videos.restore(values.get("video_approvals"));
                // Persist only the approval keys that still match the current files.
                saveApprovals();saveVideoApprovals();
                muted=prefs.getBoolean("muted",false);explorationClock.configure(minutes,0);
                auditioned.clear();watchedVideos.clear();round=null;sequence=new FindAnimalSequence();selectionDraft=null;shelfMode=0;
                navigate(PARENT);notice("设置已恢复，当前开放图卡"+library.count()+"种。");
            }).show();
    }
    private String version() {
        try {return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){return "未知";}
    }
    private void credits() {
        stopAudio();render();ScrollView scroll=new ScrollView(this);TextView content=text(library.credits()+(videos==null?"":videos.credits()),17);content.setTextIsSelectable(true);scroll.addView(content);
        new AlertDialog.Builder(this).setTitle("素材来源与授权").setView(scroll).setPositiveButton("返回",null).show();
    }
    private void initOfflineVoice() {
        try {
            tts=new TextToSpeech(this,result->new android.os.Handler(android.os.Looper.getMainLooper()).post(()-> {
                if(destroyed || tts==null || result!=TextToSpeech.SUCCESS)return;
                try {
                    if(tts.getVoices()!=null)for(Voice voice:tts.getVoices()) {
                        String country=voice.getLocale().getCountry();
                        if("zh".equals(voice.getLocale().getLanguage()) && (country.isEmpty() || "CN".equals(country))
                            && !voice.isNetworkConnectionRequired() && (voice.getFeatures()==null || !voice.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))) {
                            ttsReady=tts.setVoice(voice)==TextToSpeech.SUCCESS;if(ttsReady)break;
                        }
                    }
                    tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                        @Override public void onStart(String id) {}
                        @Override public void onDone(String id) {finish(id);}
                        @Override public void onError(String id) {finish(id);}
                        private void finish(String id) {runOnUiThread(()->{if(current(id)){stopAudio();render();}});}
                    });render();
                } catch(RuntimeException e){ttsReady=false;}
            }));
        } catch(RuntimeException e){tts=null;}
    }
    private boolean current(String id) {return !destroyed && id.equals(Integer.toString(playbackToken));}
    @SuppressWarnings("deprecation") private boolean focus() {
        focused=audio.requestAudioFocus(focusListener,AudioManager.STREAM_MUSIC,AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        if(!focused)status.setText("暂时不能播放，请稍后再点");return focused;
    }
    private void speak(String value) {
        stopAudio();render();if(page==REST)return;if(muted || !ttsReady){status.setText(value+" · 请家长一起读");return;}
        if(!focus())return;int token=playbackToken;
        if(tts.speak(value,TextToSpeech.QUEUE_FLUSH,null,Integer.toString(token))==TextToSpeech.ERROR) {stopAudio();status.setText(value+" · 请家长一起读");}
    }
    private void playCall() {playAnimalCall(index,page==PREVIEW);}
    private void playAnimalCall(int chosen,boolean preview) {
        if(soundPlaying){stopAudio();render();return;}
        stopAudio();
        if(muted || !(preview && parentUnlocked?library.available(chosen,true):childAvailable(chosen)) || !library.hasSound(chosen,preview) || !focus())return;
        final int token=playbackToken;final String key=library.previewKey(chosen),path=library.assetPath(chosen,preview,"sound");
        soundPlaying=true;render();if(page==REST)return;status.setText("准备叫声……");
        worker.execute(()-> {
            File clip=new File(getCacheDir(),"animal-"+sessionId+"-"+token+".wav");
            try {
                try(InputStream in=getAssets().open(path);FileOutputStream out=new FileOutputStream(clip)) {
                    byte[] bytes=new byte[8192];int n;
                    while((n=in.read(bytes))!=-1) {
                        if(destroyed || token!=playbackToken || Thread.currentThread().isInterrupted())throw new java.io.IOException("Cancelled");
                        out.write(bytes,0,n);
                    }
                }
                runOnUiThread(()-> {
                    if(destroyed || token!=playbackToken){clip.delete();return;}
                    prepareCall(clip,token,chosen,preview,key);
                });
            } catch(Exception e){clip.delete();runOnUiThread(()->{if(!destroyed && token==playbackToken){stopAudio();render();status.setText("叫声暂不可用，请再点一次");}});}
        });
    }
    @SuppressWarnings("deprecation") private void prepareCall(File clip,int token,int chosen,boolean preview,String key) {
        try {
            playingFile=clip;MediaPlayer mp=new MediaPlayer();player=mp;mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
            try(FileInputStream in=new FileInputStream(clip)){mp.setDataSource(in.getFD());}
            mp.setOnPreparedListener(ready->{if(!destroyed && token==playbackToken && player==ready) {
                try {ready.start();status.setText(soundGame && page==GAME?"正在听叫声……":"正在听："+library.soundLabel(chosen,preview));}
                catch(RuntimeException e){stopAudio();render();status.setText("叫声暂不可用");}
            }});
            mp.setOnCompletionListener(done->{if(!destroyed && token==playbackToken && player==done) {
                if(preview && !key.isEmpty())auditioned.add(key);stopAudio();render();
            }});
            mp.setOnErrorListener((failed,what,extra)->{if(!destroyed && token==playbackToken && player==failed){stopAudio();render();status.setText("叫声暂不可用");}return true;});
            mp.prepareAsync();
        } catch(Exception e){stopAudio();render();status.setText("叫声暂不可用");}
    }
    @SuppressWarnings("deprecation") private void stopAudio() {
        playbackToken++;soundPlaying=false;
        if(page==VIDEO)page=videoReturn;
        videoPause.stop();
        activityVideo=null;
        closeVideoFullscreen(false);videoFrame=null;videoBody=null;inlineVideoSize=null;
        if(activityPlayer!=null){MediaPlayer old=activityPlayer;activityPlayer=null;old.release();}
        pauseVideo=null;
        if(videoFile!=null){videoFile.delete();videoFile=null;}
        if(tts!=null)tts.stop();if(player!=null){player.release();player=null;}
        if(playingFile!=null){playingFile.delete();playingFile=null;}
        if(focused){focused=false;audio.abandonAudioFocus(focusListener);}
    }
    private void backHome() {parentUnlocked=false;galleryPreview=false;navigate(HOME);}
    private void back() {
        if(page==VIDEO && fullscreenVideo!=null)closeVideoFullscreen(true);
        else if(page==VIDEO)navigate(videoReturn);
        else if(page==REVIEW)returnToRound();
        else if(page==PREVIEW)navigate(galleryPreview?CATEGORY:PARENT);
        else if(page==CATEGORY && galleryPreview) {galleryPreview=false;navigate(PARENT);}
        else if(page==SELECT)navigate(PARENT);
        else if(page==REST){ /* Rest requires an adult restart; back cannot bypass it. */ }
        else if(page==CARD && shelfMode>0)navigate(SHELF);
        else if(page==CARD && browseFilter!=-1)navigate(CATEGORY);
        else if(page!=HOME)backHome();
    }
    @Override public void onBackPressed() {if(page==HOME || page==REST)super.onBackPressed();else back();}
    @Override public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        // render() retains an active video surface; the window/layout changes its size.
        render();
    }
    @Override public void onSaveInstanceState(Bundle state) {
        if(fullscreenVideo!=null)state.putInt("video_orientation_before_fullscreen",orientationBeforeFullscreen);
        int savedPage=page==VIDEO?videoReturn:page;
        if(galleryPreview)savedPage=HOME;
        state.putInt("page",savedPage);state.putInt("animal",index);
        state.putInt("browse_filter",browseFilter);
        state.putInt("shelf_mode",shelfMode);state.putString("shelf_order",shelfOrder);state.putBoolean("sound_game",soundGame);
        if((savedPage==GAME || savedPage==REVIEW) && round!=null) {
            state.putInt("target",round.target);state.putIntArray("choices",round.choices());state.putBoolean("solved",round.solved());state.putString("hint",hint);
            state.putIntArray("pool",sequence.savedPool());state.putIntArray("remaining",sequence.savedRemaining());
        }
        super.onSaveInstanceState(state);
    }
    @Override protected void onResume() {
        super.onResume();foreground=true;render();sessionHandler.removeCallbacks(sessionTick);sessionHandler.post(sessionTick);
    }
    @Override protected void onPause() {
        foreground=false;trackTime();sessionHandler.removeCallbacks(sessionTick);
        stopAudio();parentUnlocked=false;if(page==PARENT || page==PREVIEW || page==SELECT || galleryPreview)page=HOME;galleryPreview=false;render();super.onPause();
    }
    @Override protected void onDestroy() {destroyed=true;sessionHandler.removeCallbacks(sessionTick);stopAudio();worker.shutdownNow();if(tts!=null){tts.shutdown();tts=null;}super.onDestroy();}
}
