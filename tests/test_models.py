"""Compile the actual Java models and verify opened-pool and checksum boundaries."""
from pathlib import Path
import subprocess
import tempfile
import os
import shutil
import unittest

PROJECT=Path(__file__).resolve().parents[1]
JAVA=Path(os.environ['JAVA_HOME'])/'bin' if os.environ.get('JAVA_HOME') else Path(shutil.which('javac') or '/missing/javac').parent
SOURCE=PROJECT/'android/app/src/main/java/local/animal/explorer'


class ModelTests(unittest.TestCase):
    def run_java(self, name, body, sources):
        with tempfile.TemporaryDirectory(prefix='animal-model-') as temp:
            harness=Path(temp)/(name+'.java');harness.write_text(body)
            subprocess.run([str(JAVA/'javac'),'-source','8','-target','8','-encoding','UTF-8','-d',temp,
                            *[str(SOURCE/s) for s in sources],str(harness)],check=True,capture_output=True)
            subprocess.run([str(JAVA/'java'),'-cp',temp,name],check=True,capture_output=True)

    def test_review_completion_keeps_parent_gate_and_requires_sound_for_audible_clips(self):
        self.run_java('PreviewCheck','''import local.animal.explorer.*;
public class PreviewCheck {
 public static void main(String[] args){
  for(boolean preview:new boolean[]{false,true})
   for(boolean unlocked:new boolean[]{false,true})
    for(boolean audio:new boolean[]{false,true})
     for(boolean muted:new boolean[]{false,true}){
      boolean result=VideoPreviewRules.canCompleteReview(preview,unlocked,audio,muted);
      if(!preview || !unlocked){if(result)throw new AssertionError("parent gate");}
      else if(audio && muted){if(result)throw new AssertionError("sound review");}
      else if(!result)throw new AssertionError("review blocked");
     }
 }
}''',['VideoPreviewRules.java'])

    def test_gallery_keeps_pending_and_revoked_animals_out_of_child_photos(self):
        self.run_java('GalleryApprovalCheck','''import local.animal.explorer.*;
public class GalleryApprovalCheck {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  int[] prepared=new int[AnimalCatalog.IDS.length];for(int i=0;i<prepared.length;i++)prepared[i]=i;
  int[] opened={0,1,1,-1,999};
  int[] child=AnimalGallery.members(-1,opened,prepared,false);
  check(child.length==2 && child[0]==0 && child[1]==1);
  check(AnimalGallery.members(-1,opened,prepared,true).length==AnimalCatalog.IDS.length);
  check(AnimalGallery.members(-1,new int[]{1},prepared,false).length==1);
  check(AnimalGallery.members(-1,new int[]{},prepared,false).length==0);
  check(AnimalGallery.members(-1,null,prepared,false).length==0);
  check(AnimalGallery.members(-1,opened,null,true).length==0);
 }
}''',['AnimalCatalog.java','AnimalGallery.java'])

    def test_gallery_partitions_categories_and_cross_lists_underground(self):
        self.run_java('GalleryCategoryCheck','''import local.animal.explorer.*;
public class GalleryCategoryCheck {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  int[] all=new int[AnimalCatalog.IDS.length];for(int i=0;i<all.length;i++)all[i]=i;
  int total=0;
  for(int group=0;group<AnimalCatalog.CATEGORY_IDS.length;group++){
   int[] ids=AnimalGallery.members(group,all,null,false);total+=ids.length;
   check(ids.length==AnimalCatalog.members(group).length);
   for(int id:ids)check(AnimalCatalog.category(id)==group);
  }
  check(total==AnimalCatalog.IDS.length);
  int[] underground=AnimalGallery.members(-2,all,null,false);check(underground.length==10);
  for(int id:underground)check(AnimalCatalog.UNDERGROUND[id]);
  check(AnimalGallery.members(-2,new int[]{underground[0]},all,false).length==1);
  check(AnimalGallery.members(-3,all,all,true).length==0);
  check(AnimalGallery.members(999,all,all,true).length==0);
  check(AnimalGallery.columns(320)==2 && AnimalGallery.columns(599)==2);
  check(AnimalGallery.columns(600)==3 && AnimalGallery.columns(960)==3);
 }
}''',['AnimalCatalog.java','AnimalGallery.java'])

    def test_video_pause_does_not_resume_or_prepare_after_stop(self):
        self.run_java('VideoCheck','''import local.animal.explorer.*;
public class VideoCheck {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] a){
  VideoPauseState state=new VideoPauseState();
  check(!state.canToggle() && !state.resume() && !state.prepared());
  state.begin();check(!state.canToggle() && !state.pause());
  check(state.prepared() && state.canToggle() && !state.isPaused());
  check(state.pause() && state.isPaused() && !state.pause());
  check(state.resume() && !state.isPaused() && !state.resume());
  state.stop();check(!state.canToggle() && !state.resume() && !state.prepared());
  state.begin();state.stop();check(!state.prepared());
 }
}''',['VideoPauseState.java'])

    def test_pending_video_entry_survives_without_bypassing_parent_confirmation(self):
        self.run_java('VideoEntryCheck','''import local.animal.explorer.*;
public class VideoEntryCheck {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  String hash=new String(new char[64]).replace('\\0','a');
  ParentApprovals approvals=new ParentApprovals();
  approvals.register(0,"cat",hash,hash);approvals.register(1,"zebra",hash,hash);
  approvals.restore("zebra:"+hash+":"+hash+"\\n");
  String saved=approvals.saved();
  check(VideoEntryState.action(true,approvals.contains(0),false)==VideoEntryState.PARENT_PREVIEW);
  check(VideoEntryState.action(true,approvals.contains(0),true)==VideoEntryState.PLAY);
  check(!approvals.contains(0) && saved.equals(approvals.saved()));
  check(VideoEntryState.action(true,approvals.contains(1),false)==VideoEntryState.PLAY);
  check(VideoEntryState.action(false,true,true)==VideoEntryState.NONE);
  check(VideoEntryState.action(false,false,false)==VideoEntryState.NONE);
  approvals.approve(0);
  check(VideoEntryState.action(true,approvals.contains(0),false)==VideoEntryState.PLAY);
  approvals.revoke(0);
  check(VideoEntryState.action(true,approvals.contains(0),false)==VideoEntryState.PARENT_PREVIEW);
 }
}''',['VideoEntryState.java','ParentApprovals.java'])

    def test_round_and_sequence_reject_unopened_and_corrupt_restore(self):
        self.run_java('RoundCheck','''import local.animal.explorer.*; import java.util.*;
public class RoundCheck {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] a){
  Random rng=new Random(9);int[] ready={0,1,2,3,4,5,6,7};int previous=-1;
  FindAnimalSequence seq=new FindAnimalSequence();
  for(int cycle=0;cycle<100;cycle++){
   Set<Integer> seen=new HashSet<>();
   for(int i=0;i<ready.length;i++){
    int target=seq.next(ready,previous,rng);check(target!=previous && seen.add(target));previous=target;
    FindAnimalRound r=FindAnimalRound.forTarget(ready,target,3,rng);
    check(r!=null && r.choices().length==2 && r.left!=r.right);
    check(!r.answer(-1) && !r.solved());check(r.answer(target) && r.solved());
    check(FindAnimalRound.restore(ready,target,r.choices(),true).solved());
    check(FindAnimalRound.restore(new int[]{},target,r.choices(),true)==null);
   }
  }
  check(FindAnimalRound.forTarget(new int[]{0},0,rng)==null);
  check(FindAnimalRound.forTarget(new int[]{0,1},7,rng)==null);
  check(FindAnimalRound.restore(ready,0,new int[]{0,0},false)==null);
  check(FindAnimalRound.restore(ready,0,new int[]{0,1,2},false)==null);
  seq=new FindAnimalSequence();int target=seq.next(ready,-1,rng);
  FindAnimalSequence restored=FindAnimalSequence.restore(seq.savedPool(),seq.savedRemaining(),target);
  check(restored!=null);
  for(int i=0;i<7;i++){int next=seq.next(ready,target,rng);check(next==restored.next(ready,target,rng));target=next;}
  for(int i=0;i<20;i++){int next=seq.next(new int[]{0,1,0,-1,999},target,rng);check((next==0 || next==1)&&next!=target);target=next;}
  check(seq.next(new int[]{0},target,rng)==-1);
  check(FindAnimalSequence.restore(new int[]{0,1},new int[]{0},0)==null);
 }
}''',['AnimalCatalog.java','FindAnimalRound.java','FindAnimalSequence.java'])

    def test_found_review_requires_solved_opened_target_and_keeps_round(self):
        self.run_java('ReviewCheck','''import local.animal.explorer.*; import java.util.*;
public class ReviewCheck {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] a){
  int[] opened={0,1,2,3,4,5,6,7};Random rng=new Random(17);
  FindAnimalSequence sequence=new FindAnimalSequence();
  int target=sequence.next(opened,-1,rng);
  FindAnimalRound round=FindAnimalRound.forTarget(opened,target,rng);
  int[] choices=round.choices(),remaining=sequence.savedRemaining();
  check(round.reviewTarget(opened)==-1);
  int wrong=choices[0]==target?choices[1]:choices[0];
  check(!round.answer(wrong) && round.reviewTarget(opened)==-1);
  check(round.answer(target) && round.reviewTarget(opened)==target);
  for(int i=0;i<5;i++){
   FindAnimalRound returned=FindAnimalRound.restore(opened,round.target,round.choices(),round.solved());
   check(returned!=null && returned.solved() && returned.target==target);
   check(Arrays.equals(choices,returned.choices()) && Arrays.equals(remaining,sequence.savedRemaining()));
   round=returned;
  }
  check(round.reviewTarget(new int[]{wrong})==-1 && round.reviewTarget(null)==-1);
  check(FindAnimalRound.restore(new int[]{target},target,choices,true)==null);
  check(FindAnimalRound.restore(new int[]{wrong},target,choices,true)==null);
  FindAnimalSequence rotated=FindAnimalSequence.restore(sequence.savedPool(),sequence.savedRemaining(),target);
  check(rotated!=null && Arrays.equals(remaining,rotated.savedRemaining()));
  int next=rotated.next(opened,target,rng);check(next!=target);
  check(round.solved() && Arrays.equals(choices,round.choices()));
 }
}''',['AnimalCatalog.java','FindAnimalRound.java','FindAnimalSequence.java'])

    def test_parent_approvals_bind_both_hashes_and_stable_id(self):
        self.run_java('ApprovalCheck','''import local.animal.explorer.*;
public class ApprovalCheck {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 static String digest(char c){String s="";for(int i=0;i<64;i++)s+=c;return s;}
 public static void main(String[] a){
  String p=digest('a'),s=digest('b'),changed=digest('c');
  ParentApprovals ledger=new ParentApprovals();ledger.register(0,"cat",p,s);
  check(!ledger.contains(0));ledger.approve(0);String saved=ledger.saved();check(ledger.contains(0));
  ParentApprovals fresh=new ParentApprovals();fresh.register(0,"cat",p,s);fresh.restore(saved);check(fresh.contains(0));
  fresh.revoke(0);check(fresh.saved().isEmpty());fresh.approve(99);check(fresh.size()==0);
  for(int which=0;which<3;which++){
   ParentApprovals changedLedger=new ParentApprovals();
   changedLedger.register(0,which==0?"dog":"cat",which==1?changed:p,which==2?changed:s);
   changedLedger.restore(saved);check(!changedLedger.contains(0));
  }
  ledger.register(0,"cat",p,changed);check(!ledger.contains(0));
  ledger.approve(0);ledger.register(0,"cat","invalid",s);check(!ledger.contains(0) && ledger.key(0).isEmpty());
  fresh.register(2,"pig","invalid",s);fresh.approve(2);check(!fresh.contains(2));
  fresh.restore(null);check(fresh.size()==0);
  ParentApprovals old=new ParentApprovals();old.register(0,"cat",p,s);old.register(1,"dog",p,s);
  old.approve(0);old.approve(1);String oldKeys=old.saved();
  ParentApprovals expanded=new ParentApprovals();
  String[] animals={"cat","dog","cow","sheep","horse","pig","chicken","duck"};
  for(int i=0;i<animals.length;i++)expanded.register(i,animals[i],p,s);
  expanded.restore(oldKeys);check(expanded.size()==2 && expanded.contains(0) && expanded.contains(1));
  check(expanded.saved().equals(oldKeys));
  for(int i=2;i<animals.length;i++)check(!expanded.contains(i));
 }
}''',['ParentApprovals.java'])


if __name__=='__main__':unittest.main()
