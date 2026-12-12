package local.animal.explorer;

/** Selects gallery photos from the same approved pool used by child cards. */
public final class AnimalGallery {
    private AnimalGallery() {}
    public static int columns(int widthDp) { return widthDp>=600?3:2; }
    public static int[] members(int filter,int[] opened,int[] prepared,boolean adult) {
        boolean[] eligible=new boolean[AnimalCatalog.IDS.length];
        int[] pool=adult?prepared:opened;
        if(pool!=null)for(int id:pool)if(id>=0 && id<eligible.length)eligible[id]=true;
        int count=0;
        for(int id=0;id<eligible.length;id++)if(eligible[id] && matches(id,filter))count++;
        int[] result=new int[count];int at=0;
        for(int id=0;id<eligible.length;id++)if(eligible[id] && matches(id,filter))result[at++]=id;
        return result;
    }
    private static boolean matches(int id,int filter) {
        return filter==-1 || (filter==-2?AnimalCatalog.UNDERGROUND[id]:
            filter>=0 && filter<AnimalCatalog.CATEGORY_IDS.length && AnimalCatalog.category(id)==filter);
    }
}
