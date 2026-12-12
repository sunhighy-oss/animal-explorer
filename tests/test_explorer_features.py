"""Exercise the actual Java selection, usage-clock, transfer and call-pool models."""
from pathlib import Path
import subprocess
import tempfile
import os
import shutil
import unittest

PROJECT=Path(__file__).resolve().parents[1]
JAVA=Path(os.environ['JAVA_HOME'])/'bin' if os.environ.get('JAVA_HOME') else Path(shutil.which('javac') or '/missing/javac').parent
SOURCE=PROJECT/'android/app/src/main/java/local/animal/explorer'

class FeatureTests(unittest.TestCase):
    def run_model(self, body):
        with tempfile.TemporaryDirectory(prefix='animal-features-') as temp:
            harness=Path(temp)/'FeatureCheck.java'
            harness.write_text('''import local.animal.explorer.*;import java.util.*;import java.io.*;
public class FeatureCheck {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args)throws Exception {
'''+body+'\n}}')
            subprocess.run([str(JAVA/'javac'),'-source','8','-target','8','-encoding','UTF-8','-d',temp,
                *[str(SOURCE/s) for s in ['AnimalCatalog.java','ExplorerCollections.java','ExplorationClock.java','SettingsBackup.java','ParentApprovals.java','FindAnimalRound.java']],str(harness)],check=True,capture_output=True)
            result=subprocess.run([str(JAVA/'java'),'-cp',temp,'FeatureCheck'],capture_output=True,text=True)
            self.assertEqual(result.returncode,0,result.stderr)

    def test_selection_never_expands_approval_pool_and_empty_is_not_all(self):
        self.run_model('''
int[] all={0,1,2,2,-1,999};String cat=AnimalCatalog.IDS[0], dog=AnimalCatalog.IDS[1];
check(Arrays.equals(ExplorerCollections.filter(all,false,""),new int[]{0,1,2}));
check(Arrays.equals(ExplorerCollections.filter(all,true,cat+",unknown,"+dog),new int[]{0,1}));
check(ExplorerCollections.filter(all,true,"").length==0);
check(ExplorerCollections.filter(new int[]{1},true,cat).length==0);
check(ExplorerCollections.filter(null,false,"").length==0);
''')

    def test_collections_hide_revoked_out_of_session_and_unknown_ids(self):
        self.run_model('''
String a=AnimalCatalog.IDS[0],b=AnimalCatalog.IDS[1],c=AnimalCatalog.IDS[2];
String saved=a+","+b+","+a+",unknown,"+c;
check(Arrays.equals(ExplorerCollections.ordered(new int[]{2,0},saved),new int[]{0,2}));
check(ExplorerCollections.toggle(a,a).isEmpty());
check(ExplorerCollections.toggle("","unknown").isEmpty());
String recent="";for(int i=0;i<15;i++)recent=ExplorerCollections.visit(recent,AnimalCatalog.IDS[i]);
check(ExplorerCollections.ids(recent).size()==10);
recent=ExplorerCollections.visit(recent,AnimalCatalog.IDS[10]);
check(recent.startsWith(AnimalCatalog.IDS[10]+","));check(ExplorerCollections.ids(recent).size()==10);
check(ExplorerCollections.ordered(new int[0],recent).length==0);
''')

    def test_sound_rounds_need_two_distinct_approved_recordings(self):
        self.run_model('''
String[] hashes=new String[AnimalCatalog.IDS.length];hashes[0]="same";hashes[1]="same";hashes[2]="other";hashes[3]="";
check(Arrays.equals(ExplorerCollections.soundPool(new int[]{0,1,2,3,999,-1},hashes),new int[]{0,2}));
int[] pool=ExplorerCollections.soundPool(new int[]{1,2},hashes);
for(int n=0;n<100;n++){FindAnimalRound r=FindAnimalRound.create(pool,-1,new Random(n));check(r!=null);check(r.left!=r.right);check(r.answer(r.target));}
check(FindAnimalRound.create(ExplorerCollections.soundPool(new int[]{0,1},hashes),-1,new Random())==null);
check(ExplorerCollections.soundPool(new int[]{3},hashes).length==0);
''')

    def test_clock_counts_child_foreground_but_not_parent_or_background(self):
        self.run_model('''
ExplorationClock c=new ExplorationClock(5,0);
c.update(1000,true);c.update(11000,false);check(c.used()==10000);
c.update(90000,false);check(c.used()==10000);
c.update(100000,true);c.update(105000,false);check(c.used()==15000);
ExplorationClock restored=new ExplorationClock(5,c.used());check(restored.used()==15000);
restored.update(0,true);restored.update(285000,true);check(restored.expired());
restored.update(900000,true);check(restored.expired());
restored.restart();check(!restored.expired() && restored.used()==0);
''')

    def test_clock_handles_disabled_negative_and_monotonic_reset(self):
        self.run_model('''
ExplorationClock c=new ExplorationClock(0,-100);c.update(0,true);c.update(999999,true);check(c.used()==0 && !c.expired());
c.configure(5,0);c.update(200,true);c.update(100,true);check(c.used()==0);c.update(110,true);check(c.used()==10);
boolean threw=false;try{c.configure(1,0);}catch(IllegalArgumentException e){threw=true;}check(threw);
c.configure(5,Long.MAX_VALUE);check(c.expired());
''')

    def test_backup_roundtrip_all_settings_and_checksum_bound_approvals(self):
        self.run_model('''
String sha=String.join("",Collections.nCopies(64,"a")),other=String.join("",Collections.nCopies(64,"b"));
ParentApprovals old=new ParentApprovals();old.register(0,AnimalCatalog.IDS[0],sha,sha);old.approve(0);
Map<String,String> data=new HashMap<>();data.put("parent_approvals",old.saved());data.put("video_approvals",old.saved());
data.put("favorites",AnimalCatalog.IDS[0]);data.put("session_animals",AnimalCatalog.IDS[0]);data.put("recent_animals",AnimalCatalog.IDS[0]);
data.put("last_animal",AnimalCatalog.IDS[0]);data.put("muted","true");data.put("descriptions_enabled","true");data.put("session_selection_enabled","true");data.put("session_limit_minutes","10");
Map<String,String> restored=SettingsBackup.decode(new ByteArrayInputStream(SettingsBackup.encode(data)));check(restored.equals(data));
ParentApprovals same=new ParentApprovals();same.register(0,AnimalCatalog.IDS[0],sha,sha);same.restore(restored.get("parent_approvals"));check(same.contains(0));
ParentApprovals changed=new ParentApprovals();changed.register(0,AnimalCatalog.IDS[0],sha,other);changed.restore(restored.get("parent_approvals"));check(!changed.contains(0));
''')

    def test_invalid_oversized_or_other_app_backup_is_rejected_before_restore(self):
        self.run_model('''
for(String text:new String[]{"format=99\\npackage=local.animal.explorer", "format=1\\npackage=local.transport.explorer", "format=1\\npackage=local.animal.explorer\\nmuted=maybe", "format=1\\npackage=local.animal.explorer\\nsession_limit_minutes=-1", "format=1\\npackage=local.animal.explorer\\nparent_approvals=cat:not-a-hash", "format=1\\npackage=local.animal.explorer\\nunknown_key=true", "format=1\\npackage=local.animal.explorer\\nfavorites=\\\\uZZZZ"}){
 boolean threw=false;try{SettingsBackup.decode(new ByteArrayInputStream(text.getBytes("UTF-8")));}catch(IOException e){threw=true;}check(threw);
}
boolean threw=false;try{SettingsBackup.decode(new ByteArrayInputStream(new byte[128*1024+1]));}catch(IOException e){threw=true;}check(threw);
''')

    def test_backup_defaults_and_unknown_animals_do_not_create_child_access(self):
        self.run_model('''
Map<String,String> data=new HashMap<>();data.put("favorites","missing,"+AnimalCatalog.IDS[0]);data.put("session_selection_enabled","true");
Map<String,String> restored=SettingsBackup.decode(new ByteArrayInputStream(SettingsBackup.encode(data)));
check(restored.get("favorites").equals(AnimalCatalog.IDS[0]));check(restored.get("muted").equals("false"));check(restored.get("parent_approvals").isEmpty());
check(ExplorerCollections.filter(new int[]{0},Boolean.parseBoolean(restored.get("session_selection_enabled")),restored.get("session_animals")).length==0);
''')

if __name__=='__main__':unittest.main()
