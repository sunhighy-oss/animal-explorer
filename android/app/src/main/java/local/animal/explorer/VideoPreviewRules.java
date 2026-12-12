package local.animal.explorer;

/** Called only after playback completion; silent originals need visual parent review. */
public final class VideoPreviewRules {
    private VideoPreviewRules() {}
    public static boolean canCompleteReview(boolean preview, boolean unlocked, boolean hasAudio, boolean muted) {
        return preview && unlocked && (!hasAudio || !muted);
    }
}
