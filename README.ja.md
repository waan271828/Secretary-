<p align="center">
  <img src="app/src/main/res/drawable-nodpi/secretary_icon_0.png" width="112" alt="Secretary logo">
</p>
<h1 align="center">Secretary</h1>
<p align="center">Android 向け個人プランナー。毎日の予定を整理し、集中して目標へ進む。</p>
<p align="center"><a href="README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.ja.md">日本語</a> · <a href="README.ru.md">Русский</a></p>

> 0.33.0 では動くグラデーションとタスク完了アニメーション、睡眠記録とアラームを追加しました。今日のアラームアイコンから通知・正確なアラーム・全画面表示を許可し、10秒後のテストを実行してください。就寝時に計測を始め、「起きました」を押すと、起床時刻を記録し、振り返りと予定作成に進みます。睡眠は推定で、後から編集できます。

## 主な機能

- **タスクとカレンダー：** オフラインで作成・編集・検索・完了。繰り返しにも対応。
- **集中タイマー：** 設定可能なポモドーロ、タスクとの連携、履歴と通知。
- **適応型プランニング：** 期限、優先度、体調や休憩を考慮。変更前に確認できます。
- **目標と統計：** 長期目標、活動時間、休憩、日々の振り返りを記録。
- **AI ワークスペース：** 任意の実験的な ChatGPT ログイン、会話、プロフィール、確認可能なタスク提案。
- **Google Sheets：** 任意の認証付き双方向同期、競合の確認、CSV インポート。
- **ウィジェット：** スクロール可能な今日のタスクとショートカット。
- **外観：** 5 種類の配色、ライト・ダーク・システム設定、Android 12 以降の Material You ダイナミックカラー、v0.18.1 の 12 種類のアイコン。

## デザイン

Orbit Flow は円形グラデーションタイマー、丸みのあるタスクカード、フローティングナビゲーションを組み合わせています。配色とアプリアイコンは個別に選べます。

<!-- SCREENSHOTS -->

## ダウンロード

[GitHub Actions](https://github.com/waan271828/Secretary-/actions) で成功した Build Secretary APK を選択し、`Secretary-release-apk` をダウンロード・展開して `app-release.apk` をインストールしてください。Android 8.0 以上が必要です。ダウンロードにはリポジトリへのアクセス権が必要な場合があります。署名証明書が同じ場合は上書き更新できます。アンインストールや証明書変更前にはバックアップしてください。

## ビルド

JDK 17、Android SDK 35、Gradle 8.9 が必要です。

```bash
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
```

## プライバシーと制限

基本データは端末に保存され、JSON バックアップに対応します。タイマー履歴と暗号化された AI 会話は別に保存されます。オンライン連携は任意です。AI には選択したデータのみが送信され、タスク変更は確認が必要です。ChatGPT ログインは実験的機能です。同期競合は手動で解決し、バックグラウンド同期や通知は Android の権限や電池設定に依存します。

アプリの UI は現在英語と日本語に対応しています。中国語とロシア語はドキュメントの翻訳です。

[変更履歴](CHANGELOG.md) · [Google Sheets 設定](integration/google-apps-script/README.md) · [問題報告](https://github.com/waan271828/Secretary-/issues)
