@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

echo === [1/3] Build ban moi nhat ===
call build.bat
if errorlevel 1 exit /b 1

echo === [2/3] Dong goi ban sach 100%% (KHONG kem tai khoan va cai dat ca nhan) ===
set STAGE=release\ModX_HTeam_AutoNgocNgay
set ZIP=release\ModX_HTeam_AutoNgocNgay_Public.zip
if exist "%STAGE%" rmdir /s /q "%STAGE%"
if exist "%ZIP%" del /f /q "%ZIP%"
mkdir "%STAGE%"

copy /Y "ModX_HTeam_AutoNgocNgay.exe" "%STAGE%\" >nul
copy /Y "README.md" "%STAGE%\" >nul
copy /Y "HDSD.md" "%STAGE%\" >nul
copy /Y "HDSD.txt" "%STAGE%\" >nul
xcopy /E /I /Y /Q "lib" "%STAGE%\lib" >nul
xcopy /E /I /Y /Q "jre" "%STAGE%\jre" >nul
mkdir "%STAGE%\data"
xcopy /E /I /Y /Q "data\shared" "%STAGE%\data\shared" >nul
if exist "data\app.ico" copy /Y "data\app.ico" "%STAGE%\data\" >nul

echo === [3/3] Nen file ZIP phat hanh ===
powershell -NoProfile -Command "Compress-Archive -Path '%STAGE%\*' -DestinationPath '%ZIP%' -Force"
if errorlevel 1 exit /b 1

echo === XONG! File share sach 100%% tai: %ZIP% ===
