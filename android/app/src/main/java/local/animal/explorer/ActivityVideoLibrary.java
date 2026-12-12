package local.animal.explorer;

import android.content.Context;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.util.HashMap;
import org.json.JSONArray;
import org.json.JSONObject;

/** Real activity clips; original audio is kept separate from standalone animal calls. */
public final class ActivityVideoLibrary {
    private final HashMap<Integer,JSONObject> records=new HashMap<>();
    private final ParentApprovals approvals=new ParentApprovals();
    public ActivityVideoLibrary(Context context) {
        try(InputStream in=context.getAssets().open("videos/index.json")) {
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
            while((n=in.read(buf))!=-1)bytes.write(buf,0,n);
            JSONArray rows=new JSONArray(bytes.toString("UTF-8"));
            for(int j=0;j<rows.length();j++) {
                JSONObject row=rows.getJSONObject(j);
                for(int i=0;i<AnimalCatalog.IDS.length;i++) {
                    if(!AnimalCatalog.IDS[i].equals(row.optString("id")))continue;
                    try {
                        double duration=row.getDouble("duration");
                        String sha=row.getString("sha256"),file=AnimalCatalog.IDS[i]+".mp4";
                        if(!row.optBoolean("preview_only") || !row.optBoolean("activity_reviewed") || !row.optBoolean("is_real_video"))continue;
                        if(!sha.equals(row.optString("inspected_sha256")) || !file.equals(row.optString("file")))continue;
                        if(Double.isNaN(duration) || duration<5.9 || duration>15.1)continue;
                        String mode=row.optString("audio_mode");
                        if(!("silent".equals(mode) || "source_audio".equals(mode)) || !"h264".equals(row.optString("codec")))continue;
                        if("source_audio".equals(mode) && !row.optString("original_sha256").equals(row.optString("audio_source_original_sha256")))continue;
                        if(row.optInt("width")!=640 || row.optInt("height")!=360)continue;
                        boolean complete=true;
                        for(String field:new String[]{"source_url","author","license","license_url","original_sha256","action"})
                            if(row.optString(field).trim().isEmpty())complete=false;
                        if(!complete)continue;
                        MessageDigest hash=MessageDigest.getInstance("SHA-256");
                        try(InputStream clip=context.getAssets().open("videos/"+file)) {
                            while((n=clip.read(buf))!=-1)hash.update(buf,0,n);
                        }
                        StringBuilder hex=new StringBuilder();
                        for(byte b:hash.digest())hex.append(String.format(java.util.Locale.US,"%02x",b&255));
                        if(!sha.equals(hex.toString()))continue;
                        records.put(i,row);approvals.register(i,AnimalCatalog.IDS[i],sha,sha);
                    } catch(Exception invalid) { /* Keep the original photo and call usable. */ }
                }
            }
        } catch(Exception missing) { records.clear(); }
    }
    public void restore(String value) {approvals.restore(value);}
    public String saved() {return approvals.saved();}
    public boolean prepared(int id) {return records.containsKey(id);}
    public boolean available(int id) {return prepared(id) && approvals.contains(id);}
    public int count() {return records.size();}
    public String key(int id) {return approvals.key(id);}
    public void approve(int id) {if(prepared(id))approvals.approve(id);}
    public void revoke(int id) {approvals.revoke(id);}
    public String path(int id) {return "videos/"+AnimalCatalog.IDS[id]+".mp4";}
    public boolean hasAudio(int id) {return prepared(id) && "source_audio".equals(records.get(id).optString("audio_mode"));}
    public String audioLabel(int id) {return hasAudio(id)?"原片音轨":"无声视频";}
    public String action(int id) {return prepared(id)?records.get(id).optString("action"):"活动视频准备中";}
    public String credits() {
        StringBuilder text=new StringBuilder();
        for(int i=0;i<AnimalCatalog.IDS.length;i++)if(prepared(i)) {
            JSONObject row=records.get(i);
            text.append(AnimalCatalog.NAMES[i]).append(" · 活动视频 · ").append(audioLabel(i)).append('\n').append(row.optString("action")).append('\n')
                .append(row.optString("author")).append(" / ").append(row.optString("license")).append('\n')
                .append(row.optString("source_url")).append('\n').append(row.optString("license_url")).append('\n')
                .append(row.optString("license_notice")).append('\n').append(row.optString("changes_note")).append("\n\n");
        }
        return text.toString();
    }
}
