import shutil
p = 'android/app/src/main/AndroidManifest.xml'
s = open(p, encoding='utf-8').read()
f = '''
<intent-filter>
  <action android:name="android.intent.action.VIEW" />
  <category android:name="android.intent.category.DEFAULT" />
  <data android:scheme="content" />
  <data android:scheme="file" />
  <data android:mimeType="*/*" />
</intent-filter>
<intent-filter>
  <action android:name="android.intent.action.VIEW" />
  <category android:name="android.intent.category.DEFAULT" />
  <data android:scheme="content" />
  <data android:scheme="file" />
</intent-filter>
'''
s = s.replace('</activity>', f + '</activity>', 1)
s = s.replace('<application', '<uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" android:maxSdkVersion="28" />\n<application', 1)
open(p, 'w', encoding='utf-8').write(s)
shutil.copy('native/MainActivity.java', 'android/app/src/main/java/com/dosyaacici/app/MainActivity.java')
