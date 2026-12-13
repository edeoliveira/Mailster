@ECHO OFF
SETLOCAL EnableExtensions EnableDelayedExpansion

SET "BASE_DIR=%~dp0"
SET "JAVA_EXE="
SET "JAVA_GUI="

IF DEFINED JAVA_HOME (
    IF EXIST "%JAVA_HOME%\bin\java.exe" (
        SET "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
        SET "JAVA_GUI=%JAVA_HOME%\bin\javaw.exe"
    ) ELSE IF EXIST "%JAVA_HOME%\java.exe" (
        SET "JAVA_EXE=%JAVA_HOME%\java.exe"
        SET "JAVA_GUI=%JAVA_HOME%\javaw.exe"
    )
)
IF NOT DEFINED JAVA_EXE SET "JAVA_EXE=java.exe"
IF NOT DEFINED JAVA_GUI SET "JAVA_GUI=javaw.exe"

SET "JAVA_BITS="
FOR /F "tokens=2 delims==" %%A IN ('"!JAVA_EXE!" -XshowSettings:properties -version 2^>^&1 ^| findstr /C:"sun.arch.data.model"') DO SET "JAVA_BITS=%%A"
SET "JAVA_BITS=!JAVA_BITS: =!"
IF "!JAVA_BITS!"=="32" (
    SET "SWT_JAR=%BASE_DIR%target\swt\swt-win32-x86.jar"
) ELSE IF "!JAVA_BITS!"=="64" (
    SET "SWT_JAR=%BASE_DIR%target\swt\swt-win32-x86_64.jar"
) ELSE (
    ECHO Could not determine Java architecture. Set JAVA_HOME to a 32-bit or 64-bit Java 8+ installation.
    EXIT /B 1
)

SET "APP_JAR=%BASE_DIR%target\Mailster-1.0.0-beta.jar"
IF NOT EXIST "!APP_JAR!" (
    ECHO Mailster has not been built. Run Maven package with -DskipTests first.
    EXIT /B 1
)
IF NOT EXIST "!SWT_JAR!" (
    ECHO SWT runtime not found: !SWT_JAR!
    ECHO Run Maven package with -DskipTests to download the platform runtimes.
    EXIT /B 1
)
IF NOT DEFINED JAVA_OPTIONS SET "JAVA_OPTIONS=-Xms256m -Xmx256m -da:ca.odell.glazedlists..."

START "" "!JAVA_GUI!" %JAVA_OPTIONS% -cp "!APP_JAR!;!SWT_JAR!;%BASE_DIR%lib\*" org.mailster.MailsterSWT
