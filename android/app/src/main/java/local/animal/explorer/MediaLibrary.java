package local.animal.explorer;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.HashSet;

/** Child content and adult audition assets have separate indexes and checksums. */
public final class MediaLibrary {
    private final HashMap<Integer,JSONObject> records=new HashMap<>();
    private final HashMap<Integer,JSONObject> candidates=new HashMap<>();
    private final ParentApprovals parentApproved=new ParentApprovals();
    private final HashSet<String> rejectedHashes=new HashSet<>(),rejectedSources=new HashSet<>();
    public MediaLibrary(Context context) {
        try {
            JSONArray policy=readArray(context,"rejected-media.json");
            for(int i=0;i<policy.length();i++) {
                JSONObject item=policy.getJSONObject(i);
                if(!item.optString("sha256").isEmpty()) rejectedHashes.add(item.optString("sha256"));
                if(!item.optString("source_url").isEmpty()) rejectedSources.add(item.optString("source_url"));
            }
        } catch(Exception invalidPolicy) { return; }
        load(context,"media",records,false);load(context,"candidates",candidates,true);
        for(Integer index:candidates.keySet()) {
            try {
                JSONObject item=candidates.get(index);
                String photo=item.getJSONObject("photo").getString("sha256");
                parentApproved.register(index,AnimalCatalog.IDS[index],photo,item.has("sound")?item.getJSONObject("sound").getString("sha256"):photo);
            } catch(Exception invalid) { /* Invalid metadata stays unavailable. */ }
        }
    }
    private JSONArray readArray(Context context,String path) throws Exception {
        try(InputStream in=context.getAssets().open(path)) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;
            while((n=in.read(buf))!=-1) out.write(buf,0,n);
            return new JSONArray(out.toString("UTF-8"));
        }
    }
    private boolean rejected(JSONObject record) {
        String source=record.optString("source_url").split("[?#]",2)[0];
        return rejectedHashes.contains(record.optString("sha256")) || rejectedHashes.contains(record.optString("original_sha256")) || rejectedSources.contains(source);
    }
    private void load(Context context,String folder,HashMap<Integer,JSONObject> output,boolean adult) {
        try {
            JSONArray array=readArray(context,folder+"/index.json");
            for(int j=0;j<array.length();j++) {
                JSONObject item=array.getJSONObject(j);
                if(adult) {
                    if(!item.optBoolean("preview_only") || item.optBoolean("reviewed") || !item.optBoolean("photo_inspected")) continue;
                } else if(!item.optBoolean("reviewed") || item.optBoolean("preview_only")) continue;
                for(int i=0;i<AnimalCatalog.IDS.length;i++) {
                    if(!AnimalCatalog.IDS[i].equals(item.optString("id"))) continue;
                    try {
                        boolean hasSound=item.has("sound");
                        if(!hasSound && AnimalCatalog.SOUND_REQUIRED[i])continue;
                        if(rejected(item.getJSONObject("photo")) || (hasSound && rejected(item.getJSONObject("sound")))) continue;
                        if(!item.getJSONObject("photo").optBoolean("is_real_photo")) continue;
                        if(hasSound && !item.getJSONObject("sound").optBoolean("is_real_recording")) continue;
                        boolean valid=true;
                        for(String kind:new String[]{"photo","sound"}) {
                            if(!item.has(kind))continue;
                            JSONObject media=item.getJSONObject(kind);String file=media.getString("file");
                            if(!file.equals(AnimalCatalog.IDS[i]+(kind.equals("photo")?".jpg":".wav"))) { valid=false;break; }
                            MessageDigest hash=MessageDigest.getInstance("SHA-256");
                            try(InputStream in=context.getAssets().open(folder+"/"+file)) {
                                byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1) hash.update(buffer,0,n);
                            }
                            StringBuilder hex=new StringBuilder();
                            for(byte value:hash.digest()) hex.append(String.format(java.util.Locale.US,"%02x",value&255));
                            if(!hex.toString().equals(media.getString("sha256"))) valid=false;
                        }
                        if(valid) output.put(i,item);
                    } catch(Exception invalidEntry) { /* Ignore incomplete or altered media. */ }
                }
            }
        } catch(Exception invalidIndex) { output.clear(); }
    }
    private String approvalKey(int index) {return parentApproved.key(index);}
    public void restoreParentApprovals(String saved) {parentApproved.restore(saved);}
    public String parentApprovalKeys() {return parentApproved.saved();}
    public void approveCandidate(int index) {
        if(candidates.containsKey(index) && !records.containsKey(index))parentApproved.approve(index);
    }
    public void revokeCandidate(int index) {parentApproved.revoke(index);}
    public int[] openedMembers() {
        int[] values=new int[count()];int at=0;
        for(int i=0;i<AnimalCatalog.IDS.length;i++) if(available(i)) values[at++]=i;
        return values;
    }
    public int preparedCount() {return records.size()+candidates.size();}
    public int[] preparedMembers() {
        int count=0;for(int i=0;i<AnimalCatalog.IDS.length;i++)if(available(i,true))count++;
        int[] result=new int[count];int at=0;
        for(int i=0;i<AnimalCatalog.IDS.length;i++)if(available(i,true))result[at++]=i;
        return result;
    }
    public String previewKey(int index) {return approvalKey(index);}
    public boolean available(int index) { return records.containsKey(index) || parentApproved.contains(index); }
    public boolean available(int index,boolean preview) { return available(index) || isCandidate(index,preview); }
    public boolean isCandidate(int index,boolean preview) { return preview && candidates.containsKey(index) && !parentApproved.contains(index); }
    private boolean candidateStorage(int index,boolean preview) { return parentApproved.contains(index) || isCandidate(index,preview); }
    public boolean isExcerpt(int index,boolean preview) {
        try {
            JSONObject item=candidateStorage(index,preview)?candidates.get(index):records.get(index);
            return item.getJSONObject("sound").optBoolean("selected_excerpt");
        } catch(Exception missing) { return false; }
    }
    public int count() { return records.size()+parentApproved.size(); }
    public int candidateCount() { return candidates.size()-parentApproved.size(); }
    public int[] candidateMembers() {
        int[] result=new int[candidateCount()];int n=0;
        for(int i=0;i<AnimalCatalog.IDS.length;i++) if(isCandidate(i,true)) result[n++]=i;
        return result;
    }
    public int[] candidateMembers(int category) {
        int[] all=AnimalCatalog.members(category);int count=0;
        for(int i:all) if(isCandidate(i,true)) count++;
        int[] result=new int[count];int n=0;
        for(int i:all) if(isCandidate(i,true)) result[n++]=i;
        return result;
    }
    public int[] members(int category,boolean preview) {
        int[] all=AnimalCatalog.members(category);int count=0;
        for(int i:all) if(preview || available(i)) count++;
        int[] result=new int[count];int n=0;
        for(int i:all) if(preview || available(i)) result[n++]=i;
        return result;
    }
    public String assetPath(int index,boolean preview,String kind) {
        return (candidateStorage(index,preview)?"candidates/":"media/")+AnimalCatalog.IDS[index]+(kind.equals("photo")?".jpg":".wav");
    }
    public String soundKey(int index) {
        if(!available(index))return "";
        try {
            JSONObject entry=candidateStorage(index,false)?candidates.get(index):records.get(index);
            return entry.getJSONObject("sound").getString("sha256");
        } catch(Exception missing) {return "";}
    }
    public boolean hasSound(int index,boolean preview) {
        JSONObject row=candidateStorage(index,preview)?candidates.get(index):records.get(index);
        return row!=null && row.has("sound");
    }
    public String soundLabel(int index,boolean preview) {
        try {
            JSONObject entry=candidateStorage(index,preview)?candidates.get(index):records.get(index);
            return entry.getJSONObject("sound").getString("label");
        } catch(Exception missing) { return "叫声待补齐"; }
    }
    public String credits() {
        StringBuilder text=new StringBuilder();
        for(int i=0;i<AnimalCatalog.IDS.length;i++) {
            if(records.containsKey(i)) appendCredits(text,i,records.get(i),false);
            if(candidates.containsKey(i)) appendCredits(text,i,candidates.get(i),!parentApproved.contains(i));
        }
        return text.length()==0?"尚未导入真实图片与实录声音。":text.toString();
    }
    private void appendCredits(StringBuilder text,int index,JSONObject item,boolean candidate) {
        text.append(AnimalCatalog.NAMES[index]).append(candidate?" · 家长试听候选，未确认\n":" · 儿童图卡\n");
        try {
            for(String kind:new String[]{"photo","sound"}) {
                if(!item.has(kind))continue;
                JSONObject record=item.getJSONObject(kind);
                text.append(kind.equals("photo")?"图片：":"声音：").append(record.getString("author"))
                    .append(" / ").append(record.getString("license")).append("\n")
                    .append(record.getString("source_url")).append("\n")
                    .append(record.getString("license_url")).append("\n")
                    .append(record.optString("license_notice")).append("\n").append(record.optString("changes_note")).append("\n")
                    .append(record.getString("description")).append("\n");
            }
        } catch(Exception ignored) {}
        text.append(candidate?item.optString("processing"):"图片已缩小；声音已截取、调整响度并淡入淡出。").append("\n\n");
    }
}
