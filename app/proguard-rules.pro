# 아치 출시 규칙(2026-12-03). 라이브러리(Firebase, Hilt, Room, Coil, Compose)는 각자 규칙을 함께 싣고 온다.

# 오류 보고와 Play 비정상 종료 화면에서 줄 번호가 보이게. 이름은 Play에 올린 mapping.txt로 되돌린다.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# enum 이름을 저장·전송한다(FieldKind.valueOf, Visibility, kind.name, 통화 코드 등). 이름이 바뀌면 옛 데이터를 못 읽는다.
-keepclassmembers enum com.arch.sns.** {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# 디버그 App Check는 디버그 빌드에만 있다(Class.forName으로 찾음). 출시 빌드에서는 경고만 무시.
-dontwarn com.google.firebase.appcheck.debug.**

# Credential Manager(Google 로그인, 2026-12-04): Play 서비스 구현을 이름으로 불러온다.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
