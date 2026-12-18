<p align="center">
  <img src="app/src/main/res/drawable-nodpi/secretary_icon_1.png" width="88" alt="Secretary logo">
</p>
<h1 align="center">Secretary</h1>
<p align="center">一日の予定を立て、一つの作業に集中し、一週間を振り返る。基本機能はオフラインでも使えます。</p>
<p align="center"><a href="README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.ja.md">日本語</a> · <a href="README.ru.md">Русский</a></p>

<p align="center"><strong><a href="https://github.com/waan271828/Secretary-/releases/latest">APK をダウンロード</a></strong> · Android 8.0+</p>

<p align="center">
  <img src="docs/screens/today.png" width="23%" alt="今日の予定（ダークモード）">
  <img src="docs/screens/calendar.png" width="23%" alt="カレンダー">
  <img src="docs/screens/ambient.png" width="23%" alt="全画面の休憩タイマー">
  <img src="docs/screens/appearance-sunrise.png" width="23%" alt="配色の選択">
</p>

## 睡眠とアラーム

今日のアラームアイコンから通知・正確なアラーム・全画面表示を許可し、10秒後のテストを実行してください。就寝時に計測を始め、「起きました」を押すと、起床時刻を記録し、振り返りと予定作成に進みます。睡眠は推定で、後から編集できます。

## 主な機能

- **タスクとカレンダー：** オフラインで作成・編集・検索・完了。繰り返しにも対応。
- **集中タイマー：** 設定可能なポモドーロ、タスクとの連携、履歴と通知。
- **適応型プランニング：** 期限、優先度、体調や休憩を考慮。変更前に確認できます。
- **目標と統計：** 長期目標、活動時間、休憩、日々の振り返りを記録。
- **AI ワークスペース：** 任意の実験的な ChatGPT ログイン、会話、プロフィール、確認可能なタスク提案。
- **Google Sheets：** 任意の認証付き双方向同期、競合の確認、CSV インポート。
- **ウィジェット：** スクロール可能な今日のタスクとショートカット。
- **外観：** 9 種類の配色、ライト・ダーク・システム設定、Android 12 以降の壁紙に合わせた配色と 12 種類のアイコン。

## デザイン

ポモドーロとストップウォッチを切り替えられます。全画面の時計は端末の回転設定に従います。配色とアプリアイコンは個別に選べます。

## ダウンロード

[最新リリース](https://github.com/waan271828/Secretary-/releases/latest) の **Assets** から **.apk** をダウンロードし、Android 8.0 以降の端末で開きます。更新前にアプリの外に JSON バックアップを保存し、上書きインストールしてください。署名が一致しない場合は、バックアップを確認するまでアプリを削除しないでください。

## ビルド

JDK 17、Android SDK 35、Gradle 8.9 が必要です。

```bash
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
```

## プライバシーと制限

基本機能はアカウントなしで使えます。JSON は暗号化されていないので安全に保管してください。AI には選択した情報が送信されます。初期設定ではタスクの変更に確認が必要です。ChatGPT ログインは実験的な機能です。Google Sheets 連携は任意です。アラームの権限を確認し、事前にテストしてください。

日本語、英語、ロシア語、中国語（簡体字・繁体字）、スペイン語、フランス語、ポルトガル語に対応しています。一部の表示は英語です。

[変更履歴](CHANGELOG.md) · [Google Sheets 設定](integration/google-apps-script/README.md) · [問題報告](https://github.com/waan271828/Secretary-/issues)
