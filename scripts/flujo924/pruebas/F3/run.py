"""Compile and test in an isolated JVM without Android, a provider, or external libraries."""
from pathlib import Path
from tempfile import TemporaryDirectory
from subprocess import run
import sys
root = Path(__file__).resolve().parent
source = Path(sys.argv[1]) if len(sys.argv)>1 else Path("app/src/main/java/com/hfrc/ottnavigator/uhdextreme/epg")
with TemporaryDirectory(prefix="xmltv-") as d:
    compile_cmd = ["java","-m","jdk.compiler/com.sun.tools.javac.Main","-d",d,
                   "-encoding","UTF-8","-source","17","-target","17","-Xlint:all,-options","-Werror"]
    run([*compile_cmd,*[str(source/(name+".java")) for name in ["EpgParser","EpgDownload","EpgPlaylist","GuidePolicy"]],
         *[str(root/(name+".java")) for name in ["EpgTests","EpgPressure","GuidePolicyTest"]]],check=True)
    for name in ["EpgTests","EpgPressure","GuidePolicyTest"]:
        run(["java","-XX:ActiveProcessorCount=2","-XX:+UseSerialGC","-Xms8m","-Xmx40m","-cp",d,
             "com.hfrc.ottnavigator.uhdextreme.epg."+name],check=True)

run([sys.executable,"-I",str(root/"sql.py")],check=True)
