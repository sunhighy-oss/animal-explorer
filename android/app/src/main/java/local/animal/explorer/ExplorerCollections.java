package local.animal.explorer;

import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.HashSet;

/** Stable animal IDs are persisted; every child list intersects current approvals. */
public final class ExplorerCollections {
    private ExplorerCollections() {}
    public static LinkedHashSet<String> ids(String csv) {
        LinkedHashSet<String> out=new LinkedHashSet<>();
        if(csv!=null)for(String id:csv.split(","))for(String known:AnimalCatalog.IDS)
            if(known.equals(id)){out.add(id);break;}
        return out;
    }
    public static String saved(Iterable<String> ids) {
        StringBuilder out=new StringBuilder();for(String id:ids){if(out.length()>0)out.append(',');out.append(id);}return out.toString();
    }
    public static int[] filter(int[] opened,boolean enabled,String selected) {
        HashSet<String> chosen=ids(selected);ArrayList<Integer> out=new ArrayList<>();HashSet<Integer> seen=new HashSet<>();
        if(opened!=null)for(int id:opened)if(id>=0 && id<AnimalCatalog.IDS.length && seen.add(id)
            && (!enabled || chosen.contains(AnimalCatalog.IDS[id])))out.add(id);
        return array(out);
    }
    public static int[] ordered(int[] allowed,String csv) {
        ArrayList<Integer> out=new ArrayList<>();
        for(String name:ids(csv))if(allowed!=null)for(int id:allowed)
            if(id>=0 && id<AnimalCatalog.IDS.length && AnimalCatalog.IDS[id].equals(name)){out.add(id);break;}
        return array(out);
    }
    public static String toggle(String csv,String id) {
        LinkedHashSet<String> set=ids(csv);if(!set.remove(id) && ids(id).contains(id))set.add(id);return saved(set);
    }
    public static String visit(String csv,String id) {
        if(!ids(id).contains(id))return saved(ids(csv));
        LinkedHashSet<String> set=new LinkedHashSet<>();set.add(id);
        for(String previous:ids(csv))if(set.size()<10)set.add(previous);
        return saved(set);
    }
    public static int[] soundPool(int[] allowed,String[] soundHashes) {
        ArrayList<Integer> out=new ArrayList<>();HashSet<String> seen=new HashSet<>();
        if(allowed!=null && soundHashes!=null)for(int id:allowed)
            if(id>=0 && id<soundHashes.length && soundHashes[id]!=null && !soundHashes[id].isEmpty() && seen.add(soundHashes[id]))out.add(id);
        return array(out);
    }
    private static int[] array(ArrayList<Integer> values) {int[] out=new int[values.size()];for(int i=0;i<out.length;i++)out[i]=values.get(i);return out;}
}
