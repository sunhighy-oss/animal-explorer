from pathlib import Path
import hashlib,importlib.util,json,tempfile,unittest
ROOT=Path(__file__).resolve().parents[1]
spec=importlib.util.spec_from_file_location('distribution_check',ROOT/'tools/verify_repository.py')
module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)

class DistributionTests(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory();self.addCleanup(self.temp.cleanup);self.root=Path(self.temp.name)
        self.file=self.root/'sample.jpg';self.file.write_bytes(b'fixture, not a real animal photo')
        self.item=dict(path='sample.jpg',sha256=hashlib.sha256(self.file.read_bytes()).hexdigest(),license='CC0',author='Fixture Author',source_url='https://example.com/source',license_url='https://creativecommons.org/publicdomain/zero/1.0/')

    def test_complete_metadata_and_matching_bytes_pass(self):
        module.verify_media_item(self.root,self.item)

    def test_changed_bytes_and_missing_file_fail(self):
        self.file.write_bytes(b'changed')
        with self.assertRaises(AssertionError):module.verify_media_item(self.root,self.item)
        self.file.unlink()
        with self.assertRaises(AssertionError):module.verify_media_item(self.root,self.item)

    def test_parent_path_absolute_path_and_symlinks_fail(self):
        for path in ['../sample.jpg',str(self.file.resolve())]:
            with self.assertRaises(AssertionError):module.verify_media_item(self.root,dict(self.item,path=path))
        link=self.root/'link.jpg';link.symlink_to(self.file)
        with self.assertRaises(AssertionError):module.verify_media_item(self.root,dict(self.item,path='link.jpg'))

    def test_unverified_attribution_and_nonapproved_license_fail(self):
        for change in [dict(author='待核'),dict(license='unknown'),dict(source_url=''),dict(license_url='')]:
            with self.assertRaises(AssertionError):module.verify_media_item(self.root,dict(self.item,**change))

    def test_private_path_and_credential_patterns_detected(self):
        for value in ['/'+ 'Users/'+'someone/home','BEGIN '+'OPENSSH '+'PRIVATE KEY',chr(34)+'device_'+''.join(['ser','ial'])+chr(34)+': '+chr(34)+'private'+chr(34),chr(34)+'access_'+''.join(['to','ken'])+chr(34)+': '+chr(34)+'private'+chr(34)]:
            self.assertIsNotNone(module.PRIVATE.search(value))

    def test_public_bundle_has_exact_counts_and_no_private_material(self):
        result=module.check(ROOT)
        self.assertEqual((result['photos'],result['videos'],result['standalone_calls']),(146,144,8))
        status=json.loads((ROOT/'OPEN_SOURCE_STATUS.json').read_text(encoding='utf-8'))
        self.assertFalse(status['publicly_published']) if status['public_url'] is None else None

if __name__=='__main__':unittest.main()
