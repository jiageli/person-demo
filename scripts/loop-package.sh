#!/usr/bin/env bash
# LOOP「打包交付」节点的真实执行体。
# 由 package 节点以 `bash scripts/loop-package.sh` 调用，规避 /bin/sh(dash) 不支持 pipefail。
# 打包源：/workspace/person-demo；文档源：/workspace/*.md（spec/backend/frontend/security/test/review 产物都在工作区根）。
# 产物：/workspace/personnel-app.zip，并复制一份到 /workspace/person-demo/personnel-app.zip。
# 注意：不把 backend/target 的 Spring Boot fat jar 放进 zip（约 61MB，超过平台单产物 20MiB 上限）；
#       BUILD.md 说明如何从源码重建，jar 仍保留在运行工作区 backend/target/personnel-service.jar。
set -euo pipefail

ROOT=/workspace
REPO=$ROOT/person-demo
cd "$REPO"

python3 - <<'PYEOF'
import glob, os, shutil, sys, zipfile

ROOT = '/workspace'
REPO = os.path.join(ROOT, 'person-demo')

required_docs = [
    'requirement.md',
    'design.md',
    'backend-report.md',
    'ui-report.md',
    'security-report.md',
    'ops-report.md',
    'test-report.md',
    'review.md',
]
optional_docs = ['delivery.md']

patterns = [
    'backend/*',
    'backend/src/**/*',
    'frontend/*',
    'frontend/src/**/*',
    'frontend/dist/**/*',
    'deploy/**/*',
    'scripts/**/*',
    'docs/**/*',
    'README.md',
    'BUILD.md',
    '.gitignore',
]

missing = []
for d in required_docs:
    if not os.path.isfile(os.path.join(ROOT, d)):
        missing.append(os.path.join(ROOT, d))
for pattern in patterns:
    matches = [f for f in glob.glob(os.path.join(REPO, pattern), recursive=True) if os.path.isfile(f)]
    if not matches:
        missing.append(os.path.join(REPO, pattern))
if not os.path.isfile(os.path.join(REPO, 'frontend/dist/index.html')):
    missing.append('frontend/dist/index.html')
if missing:
    print('缺少交付物:')
    for item in missing:
        print(' - ' + item)
    sys.exit(1)

files = {}
for pattern in patterns:
    for path in glob.glob(os.path.join(REPO, pattern), recursive=True):
        if not os.path.isfile(path):
            continue
        arc = os.path.relpath(path, REPO)
        if arc.startswith('.git/') or '/node_modules/' in arc:
            continue
        files[path] = arc

for doc in required_docs:
    path = os.path.join(ROOT, doc)
    files[path] = doc

for doc in optional_docs:
    path = os.path.join(ROOT, doc)
    if os.path.isfile(path):
        files[path] = doc
    else:
        print('WARN 缺少可选交付物: ' + doc + '（deliver 节点在打包后生成）')

zip_path = os.path.join(ROOT, 'personnel-app.zip')
if os.path.exists(zip_path):
    os.remove(zip_path)
with zipfile.ZipFile(zip_path, 'w', zipfile.ZIP_DEFLATED) as archive:
    for path, arc in sorted(files.items(), key=lambda item: item[1]):
        archive.write(path, arc)

repo_zip = os.path.join(REPO, 'personnel-app.zip')
shutil.copyfile(zip_path, repo_zip)

print('packed: ' + str(os.path.getsize(zip_path)) + ' bytes, files=' + str(len(files)))
for name in zipfile.ZipFile(zip_path).namelist()[:60]:
    print(name)
PYEOF

echo '打包完成'
