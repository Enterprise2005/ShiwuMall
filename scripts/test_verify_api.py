import contextlib
import importlib.util
import io
import json
from pathlib import Path
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location('verify_api', Path(__file__).with_name('verify-api.py'))
verify = importlib.util.module_from_spec(spec)
spec.loader.exec_module(verify)

class SmokeModeTest(unittest.TestCase):
 def test_both_real_model_and_local_modes_are_valid(self):
  for degraded in (True, False):
   with self.subTest(degraded=degraded):
    class Client:
     def call(self, path, method='GET', body=None, expected=200):
      if path in ('/auth/register', '/auth/me'): return {'id':1}
      if path == '/products': return [{'id':1}]
      if path == '/addresses': return [] if self.other else [{'id':7}]
      if path == '/chat' and method == 'POST': return {'degraded':degraded,'orders':[],'answer':'No orders'}
      return []
     def __init__(self):
      self.other = len(instances) == 1
      instances.append(self)
    instances=[]
    with patch.object(verify,'Client',Client), patch.object(Path,'read_text',return_value=json.dumps({'demoAdminPassword':'fixture'})), contextlib.redirect_stdout(io.StringIO()):
     verify.main()

if __name__ == '__main__': unittest.main()
