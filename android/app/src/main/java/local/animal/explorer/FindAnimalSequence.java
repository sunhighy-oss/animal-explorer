package local.animal.explorer;

import java.util.Arrays;
import java.util.Random;

/** One shuffled pass through the current opened pool, without scores or timers. */
public final class FindAnimalSequence {
    private int[] pool=new int[0],remaining=new int[0];
    private static int[] clean(int[] values) {
        boolean[] seen=new boolean[AnimalCatalog.IDS.length];int size=0;
        if(values!=null)for(int id:values)if(id>=0 && id<seen.length && !seen[id]) {seen[id]=true;size++;}
        int[] result=new int[size];int at=0;
        for(int id=0;id<seen.length;id++)if(seen[id])result[at++]=id;
        return result;
    }
    public int next(int[] opened,int previous,Random random) {
        int[] current=clean(opened);
        if(!Arrays.equals(current,pool)) {pool=current;remaining=new int[0];}
        if(pool.length<2) {remaining=new int[0];return -1;}
        if(remaining.length==0) {
            remaining=pool.clone();
            for(int i=remaining.length-1;i>0;i--) {
                int j=random.nextInt(i+1),value=remaining[i];remaining[i]=remaining[j];remaining[j]=value;
            }
            int last=remaining.length-1;
            if(remaining[last]==previous) {
                int j=random.nextInt(last),value=remaining[last];remaining[last]=remaining[j];remaining[j]=value;
            }
        }
        int result=remaining[remaining.length-1];remaining=Arrays.copyOf(remaining,remaining.length-1);
        return result;
    }
    public int[] savedPool() {return pool.clone();}
    public int[] savedRemaining() {return remaining.clone();}
    public static FindAnimalSequence restore(int[] pool,int[] remaining,int target) {
        if(pool==null || remaining==null || pool.length<2 || !Arrays.equals(pool,clean(pool)) || Arrays.binarySearch(pool,target)<0)return null;
        boolean[] seen=new boolean[AnimalCatalog.IDS.length];
        for(int id:remaining) {
            if(id<0 || id>=seen.length || seen[id] || id==target || Arrays.binarySearch(pool,id)<0)return null;
            seen[id]=true;
        }
        FindAnimalSequence result=new FindAnimalSequence();result.pool=pool.clone();result.remaining=remaining.clone();return result;
    }
}
