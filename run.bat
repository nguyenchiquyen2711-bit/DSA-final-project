@echo off
rem Bien dich lai tu dau va chay PUMA Shop. Bam dup file nay, hoac chay "run.bat 8090" de doi cong.
chcp 65001 >nul
cd /d "%~dp0"
set PORT=%1
if "%PORT%"=="" set PORT=8080

where javac >nul 2>nul
if errorlevel 1 (
  echo Khong tim thay javac. Hay cai JDK 17 tro len roi mo lai cua so nay.
  pause
  exit /b 1
)

if exist out rmdir /s /q out
echo [1/3] Bien dich ma nguon...
javac -encoding UTF-8 -d out -sourcepath src\main\java src\main\java\puma\Main.java src\main\java\puma\SelfTest.java src\main\java\puma\ShopTest.java src\main\java\puma\data\DataGenerator.java src\main\java\puma\data\SampleProducts.java
if errorlevel 1 (
  echo.
  echo Bien dich LOI, doc thong bao o tren.
  pause
  exit /b 1
)

echo [2/3] Chay kiem tra...
java -cp out puma.SelfTest
java -cp out puma.ShopTest

echo [3/3] Chay server. Dung de cua so nay mo, nhan Ctrl+C de dung.
echo Dong dau tien phai la: shop: N fixed products ...  (N = so san pham trong data\puma_products.jsonl)
start "" cmd /c "timeout /t 4 >nul & start http://localhost:%PORT%/"
java -cp out puma.Main %PORT%
pause
