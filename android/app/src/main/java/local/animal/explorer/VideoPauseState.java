package local.animal.explorer;

/** Reused from transport-explorer: async preparation and explicit pause/resume. */
public final class VideoPauseState {
    private static final int STOPPED=0,PREPARING=1,PLAYING=2,PAUSED=3;
    private int phase=STOPPED;
    public void begin() {phase=PREPARING;}
    public boolean prepared() {if(phase!=PREPARING)return false;phase=PLAYING;return true;}
    public boolean canToggle() {return phase==PLAYING || phase==PAUSED;}
    public boolean isPaused() {return phase==PAUSED;}
    public boolean pause() {if(phase!=PLAYING)return false;phase=PAUSED;return true;}
    public boolean resume() {if(phase!=PAUSED)return false;phase=PLAYING;return true;}
    public void stop() {phase=STOPPED;}
}
