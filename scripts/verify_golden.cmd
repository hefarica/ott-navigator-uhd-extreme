@echo off
rem Compile and run the golden mechanics suite locally.
rem Uses the Kotlin compiler and JUnit jars kept in port/.tools, so it needs no
rem Android SDK and no Gradle. On a machine with an SDK, use gradlew instead.
cd /d "%~dp0.."
set PKG=com\hfrc\ottnavigator\uhdextreme\mechanics
set M=core\mechanics\src\main\kotlin\%PKG%
set T=core\mechanics\src\test\kotlin\%PKG%
set C=.tools\kotlinc\bin\kotlinc.bat

if not exist "%C%" (
  echo NO_KOTLIN_COMPILER - put the Kotlin compiler in port\.tools\kotlinc
  exit /b 2
)
if not exist ".tools\junit.jar" (
  echo NO_JUNIT - put junit-4.13.2.jar and hamcrest-core-1.3.jar in port\.tools
  exit /b 2
)

call "%C%" -nowarn -cp ".tools\junit.jar;.tools\hamcrest.jar" -d .tools\mech.jar "%M%\Mechanics.kt" "%T%\MechanicsGoldenTest.kt" "%T%\ArchitectureTest.kt"
if errorlevel 1 (
  echo KOTLINC_FAILED
  exit /b 1
)
echo COMPILED_OK

java -cp ".tools\mech.jar;.tools\junit.jar;.tools\hamcrest.jar;.tools\kotlinc\lib\kotlin-stdlib.jar" -Dport.src.root="%CD%\core\mechanics\src\main\kotlin" org.junit.runner.JUnitCore com.hfrc.ottnavigator.uhdextreme.mechanics.MechanicsGoldenTest com.hfrc.ottnavigator.uhdextreme.mechanics.ArchitectureTest
if errorlevel 1 (
  echo SUITE_FAILED
  exit /b 1
)
echo SUITE_OK
