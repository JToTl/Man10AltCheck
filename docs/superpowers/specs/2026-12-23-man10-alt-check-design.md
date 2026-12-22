# Man10AltCheck

承認済み: Man10Scoreからサブアカウント検索だけを抽出し、Paper 1.21.8向けのMan10AltCheckにする。既存のconnection_logを読むだけで、DB構造・接続履歴の記録処理は変更しない。

## Approach
既存SQLの「対象UUIDと直接同じIPを使ったUUID」を維持する。スコアと名前色は削除。履歴記録を追加する案はユーザーが不要と指定。既存プラグインの機能を設定で無効化する案は抽出版の目的に合わない。

## Contract
- 名前: Man10AltCheck、パッケージ: red.man10.man10altcheck、Java 21 / Kotlin。
- /altcheck <名前またはUUID>、権限man10altcheck.admin（op）。結果はUUID一覧。本人を含む、重複なし、間接的なIPつながりは含めない。同一IPは候補であり同一人物の断定ではない。
- mysql.host/db/user/pass/portを維持。connection_log(uuid, ip, mcid)を検索、名前解決は既存player_data(mcid, uuid)。スキーマ変更・書き込みなし。
- 公開AltCheckApiをBukkit ServicesManagerで提供。getSubAccount(UUID/Player)同期版およびCompletableFuture版。同期版は呼び出し元が非同期スレッドで実行。DBエラーと空結果を区別。
- コマンドのDBアクセスは非同期、Bukkit応答はメインスレッド。停止時はサービス解除とタスク終了。Java/Kotlinの利用例をREADMEに記載。
- 旧パッケージのバイナリ互換は保証しない。GitHubへの公開は対象外。
