package local.animal.explorer;

/** Foreground child time only, using monotonic milliseconds; expiry survives reopening. */
public final class ExplorationClock {
    private long used,last=-1,limit;
    private boolean running;
    public ExplorationClock(int minutes,long usedMs) {configure(minutes,usedMs);}
    public void configure(int minutes,long usedMs) {
        if(minutes!=0 && minutes!=5 && minutes!=10 && minutes!=15 && minutes!=30)throw new IllegalArgumentException("duration");
        limit=minutes*60000L;used=Math.max(0,Math.min(24*60*60000L,usedMs));running=false;last=-1;
    }
    public void update(long now,boolean childActive) {
        if(running && last>=0 && now>=last)used=Math.min(24*60*60000L,used+Math.min(now-last,24*60*60000L));
        last=now;running=childActive && limit>0 && !expired();
    }
    public long used() {return used;}
    public boolean expired() {return limit>0 && used>=limit;}
    public void restart() {used=0;last=-1;running=false;}
}
