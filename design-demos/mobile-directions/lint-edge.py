import runpy,sys
from playwright.sync_api import BrowserType
original=BrowserType.launch
def launch(self,*args,**kwargs):
    if self.name=='chromium': kwargs['channel']='msedge'
    return original(self,*args,**kwargs)
BrowserType.launch=launch
sys.argv[0]='D:/codex-skills/huashu-design/scripts/design_lint.py'
runpy.run_path(sys.argv[0],run_name='__main__')
