package local.animal.explorer;

/** Keep prepared videos discoverable while preserving separate parent approval. */
public final class VideoEntryState {
    public static final int NONE=0,PLAY=1,PARENT_PREVIEW=2;
    private VideoEntryState() {}
    public static int action(boolean prepared,boolean approved,boolean parentPreview) {
        if(!prepared)return NONE;
        return approved || parentPreview?PLAY:PARENT_PREVIEW;
    }
}
