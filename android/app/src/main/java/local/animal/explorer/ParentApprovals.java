package local.animal.explorer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.TreeSet;

/** Approval is bound to an animal ID and both exact file digests, never just an index. */
public final class ParentApprovals {
    private final HashMap<Integer,String> keys=new HashMap<>();
    private final HashSet<Integer> approved=new HashSet<>();
    public void register(int index,String id,String photo,String sound) {
        if(index<0 || id==null || !id.matches("[a-z][a-z0-9_]*") || photo==null || sound==null
            || !photo.matches("[0-9a-f]{64}") || !sound.matches("[0-9a-f]{64}")) {
            keys.remove(index);approved.remove(index);return;
        }
        String key=id+":"+photo+":"+sound;
        if(!key.equals(keys.get(index)))approved.remove(index);
        keys.put(index,key);
    }
    public String key(int index) {String key=keys.get(index);return key==null?"":key;}
    public boolean contains(int index) {return approved.contains(index);}
    public void approve(int index) {if(keys.containsKey(index))approved.add(index);}
    public void revoke(int index) {approved.remove(index);}
    public void restore(String saved) {
        approved.clear();if(saved==null)return;
        HashSet<String> values=new HashSet<>();for(String value:saved.split("\n"))values.add(value);
        for(Integer index:keys.keySet())if(values.contains(keys.get(index)))approved.add(index);
    }
    public String saved() {
        StringBuilder text=new StringBuilder();
        for(Integer index:new TreeSet<Integer>(approved))text.append(keys.get(index)).append('\n');
        return text.toString();
    }
    public int size() {return approved.size();}
}
