"""Use the fork's reviewed toolchain and pinned module dependencies only."""
from pathlib import Path
import io
import os
import shutil
import sys
import time
import zipfile

src = Path(sys.argv[1]).resolve() / "kitchen"
sys.path.insert(0, str(src))
from kitchen import config, deps, mod_builder

def download(url, digest):
    # Both mirrors must supply the pinned bytes. Only retry transport failures.
    alternate = url.replace("https://repo1.maven.org/", "https://repo.maven.apache.org/")
    for attempt in range(3):
        try:
            return deps._download(alternate if attempt != 1 else url, digest)
        except OSError:
            if attempt == 2:
                raise
            time.sleep(3 * (attempt + 1))


for name, (url, digest, member) in deps.LIBS.items():
    data = download(url, digest)
    if member:
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            data = archive.read(member)
    deps._write(config.LIBS_DIR / name, data)
pins = {
    "asm-7.0.jar": "b88ef66468b3c978ad0c97fd6e90979e56155b4ac69089ba7a44e9aa7ffe9acf",
    "asm-commons-7.0.jar": "fed348ef05958e3e846a3ac074a12af5f7936ef3d21ce44a62c4fa08a771927d",
    "asm-tree-7.0.jar": "cfd7a0874f9de36a999c127feeadfbfe6e04d4a71ee954d7af3d853f0be48a6c",
    "jarjar-1.7.2.jar": "0706a455e17b67718abe212e3a77688bbe8260852fc74e3e836d9f2e76d91c27",
}
for url, name in mod_builder._JARJAR_TOOL_JARS:
    deps._write(config.BIN_DIR / "jarjar" / name, download(url + "/" + name, pins[name]))
config.WORK_DIR.mkdir(exist_ok=True)
env = config.Env(Path(shutil.which("java")), config.BIN_DIR / "APKEditor.jar",
                 Path(os.environ["RETWITCH_D8"]), Path(os.environ["RETWITCH_ANDROID_JAR"]))
shutil.copyfile(mod_builder.build_mod_dex(env), src.parent.parent / "classes.dex")
