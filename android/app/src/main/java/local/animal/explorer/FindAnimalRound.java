package local.animal.explorer;

import java.util.Random;

/** A two-photo round restricted to opened animals; no score or timer. */
public final class FindAnimalRound {
    public final int target,left,right;
    private boolean solved;
    private final int[] choices;
    private FindAnimalRound(int target,int[] choices,boolean solved) {
        this.target=target;this.choices=choices.clone();this.left=choices[0];this.right=choices[1];this.solved=solved;
    }
    public int[] choices() {return choices.clone();}
    public static int normalizeChoiceCount(int count) {return 2;}
    private static int[] eligible(int[] ready) {
        boolean[] seen=new boolean[AnimalCatalog.IDS.length];int count=0;
        if(ready!=null) for(int id:ready) if(id>=0 && id<seen.length && !seen[id]) {seen[id]=true;count++;}
        int[] result=new int[count];int at=0;
        for(int id=0;id<seen.length;id++) if(seen[id]) result[at++]=id;
        return result;
    }
    private static boolean contains(int[] values,int id) {for(int v:values)if(v==id)return true;return false;}
    public static FindAnimalRound create(int[] ready,int previous,Random random) {
        int[] pool=eligible(ready);if(pool.length<2)return null;
        int[] targets=new int[pool.length];int size=0;
        for(int id:pool)if(id!=previous)targets[size++]=id;
        int target=targets[random.nextInt(size)];
        return forTarget(pool,target,random);
    }
    public static FindAnimalRound forTarget(int[] ready,int target,Random random) {
        return forTarget(ready,target,2,random);
    }
    public static FindAnimalRound forTarget(int[] ready,int target,int requestedCount,Random random) {
        int[] pool=eligible(ready);if(pool.length<2 || !contains(pool,target))return null;
        int count=Math.min(normalizeChoiceCount(requestedCount),pool.length);
        int[] choices=new int[count];choices[0]=target;
        for(int position=1;position<count;position++) {
            int[] alternatives=new int[pool.length];int size=0;
            for(int id:pool)if(!contains(choices,position,id))alternatives[size++]=id;
            choices[position]=alternatives[random.nextInt(size)];
        }
        for(int i=count-1;i>0;i--) {int j=random.nextInt(i+1),old=choices[i];choices[i]=choices[j];choices[j]=old;}
        return new FindAnimalRound(target,choices,false);
    }
    private static boolean contains(int[] values,int length,int id) {
        for(int i=0;i<length;i++)if(values[i]==id)return true;return false;
    }
    public static FindAnimalRound restore(int[] ready,int target,int left,int right,boolean solved) {
        return restore(ready,target,new int[]{left,right},solved);
    }
    public static FindAnimalRound restore(int[] ready,int target,int[] choices,boolean solved) {
        if(choices==null || choices.length!=2)return null;
        int[] pool=eligible(ready);
        if(!contains(choices,target))return null;
        for(int i=0;i<choices.length;i++)if(!contains(pool,choices[i]) || contains(choices,i,choices[i]))return null;
        return new FindAnimalRound(target,choices,solved);
    }
    public boolean answer(int chosen) {
        if(chosen==target) {solved=true;return true;}
        return false;
    }
    public boolean solved() {return solved;}
    public int reviewTarget(int[] ready) {return solved && contains(eligible(ready),target)?target:-1;}
}
