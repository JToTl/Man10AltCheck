# Man10AltCheck Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** サブアカウント検索のみのフォークをAPI付きで提供する。
**Architecture:** JDBC repository、公開APIと実装、Bukkitコマンドを分離。DBは既存の履歴を参照するだけ。
**Tech Stack:** Kotlin 2.2.0、Java 21、Paper 1.21.8、MySQL JDBC、JUnit/H2。
**Spec:** docs/superpowers/specs/2026-12-23-man10-alt-check-design.md

## Global Constraints
名前Man10AltCheck、DB構造変更なし、本人を含む検索、同期と非同期のJava/Kotlin API。

## Review Focus
- 重複・間接一致を誤って候補に含めない。
- 不明な名前/UUIDは空結果、DB障害は例外。
- SQL入力はパラメータ化。
- 無権限で検索不可、Bukkit操作はメインスレッド。
- 停止/キュー満杯でもFutureを未完了のまま残さない。

## Task 1: DB/API
Files: build.gradle, settings.gradle, src/main/kotlin/red/man10/man10altcheck/{AltCheckApi,JdbcAltCheckRepository,DefaultAltCheckApi}.kt, src/test/kotlin/red/man10/man10altcheck/*Test.kt
Interface: getSubAccount(UUID/Player): List<UUID>, getSubAccountAsync(UUID/Player): CompletableFuture<List<UUID>>, findUuid(String): UUID?
- [x] H2で本人、直接一致、重複、間接一致除外、不明、SQL入力、障害のテストを先に作り失敗を確認。
- [x] 既存SQLの判定をPreparedStatementとuseで実装。APIと有界非同期実行・停止処理を実装。
- [x] DB/APIテストを実行。

## Task 2: Plugin and delivery
Files: src/main/kotlin/red/man10/man10altcheck/Man10AltCheck.kt, src/main/resources/{plugin,config}.yml, README.md
- [x] スコア/名前色ソースを削除し、起動、サービス登録、管理者コマンド、停止を実装。
- [x] plugin.ymlを1.21.8に更新しKotlin/MySQLのlibrariesを宣言。READMEに移行とJava/Kotlin API例を記載。
- [x] Javaから公開APIがコンパイルできることを検証し、clean build、jar内容、git diff --checkを確認。
- [x] 独立レビューを実施し重大な指摘を修正。

## Execution record
- Current clean checkoutで専用ブランチを使用。ユーザーが実装を承認済みのため追加の計画承認は求めず継続。

- Task 1: complete — H2/APIの失敗6件を確認してから実装。直接一致・非同期処理を検証。
- Task 2: complete — Paper 1.21.8 APIでJava/Kotlinコンパイル成功。公開API4種のJava呼び出しをコンパイル確認。
- Final review: 文字列ポートが3306にフォールバックする指摘を再現し、数値/文字列の互換読み込みと不正値拒否に修正。
- Final review: 停止中の名前解決後に追加接続が発生する指摘を再現し、停止状態の再確認で修正。
- Final review: 検索結果だけを検証するテスト名から、レコード不変を証明するという誤解を除去。
- Final verification: Java 21で `bash ./gradlew clean build --no-daemon` 成功。11 tests, 0 failures, 0 errors。jar内容・plugin.yml・git diff --check確認済み。
- Limits: 実際のPaperサーバーでの起動、依存ダウンロード、本番MySQL接続・照合順序・性能は未検証。旧パッケージ互換は設計どおり対象外。
- Delivery: 初回はfeat/man10-alt-checkブランチの作業ツリーで納品。その後ユーザーからGitHub Forkの作成・公開を依頼され、JToTl/Man10AltCheckへのコミット・pushを実施。
