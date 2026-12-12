#!/usr/bin/env python3
"""Run the public repository's own tests, without private source-tree dependencies."""
import os,subprocess,sys
from pathlib import Path
root=Path(__file__).resolve().parents[1]
raise SystemExit(subprocess.call([sys.executable,'-m','unittest','discover','-s','tests','-v'],cwd=root,env=dict(os.environ,PYTHONDONTWRITEBYTECODE='1')))
