set -e
J=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf classes; mkdir classes
javac -encoding utf8 -nowarn --release 8 -cp ../android30.jar -d classes src/com/aesoltec/AfroWebServ/*.java 
dalvik-exchange --dex --min-sdk-version=26 --output=classes.dex classes
rm -f u.apk a.apk; aapt package -f -M AndroidManifest.xml -S res -A assets -I $J -F u.apk
zip -q u.apk classes.dex; zip -qr u.apk lib
zipalign -f -p 4 u.apk a.apk
[ -f AfroWebServ.keystore ] || keytool -genkeypair -keystore AfroWebServ.keystore -storepass "$(cat pass.txt)" -keypass "$(cat pass.txt)" -alias afro -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=AfroWebServ, O=Aesoltec"
apksigner sign --ks AfroWebServ.keystore --ks-pass file:pass.txt --out /mnt/user-data/outputs/AfroWebServ.apk a.apk
apksigner verify /mnt/user-data/outputs/AfroWebServ.apk
