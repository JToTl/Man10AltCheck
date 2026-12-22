# Man10AltCheck

[forest611/Man10Score](https://github.com/forest611/Man10Score)から、既存の接続履歴によるサブアカウント候補検索を抽出したフォークです。Paper 1.21.8 / Java 21向けです。

## 導入

1. `build/libs/Man10AltCheck-1.0.0.jar` をサーバーの `plugins` に配置します。
2. 一度起動して停止し、`plugins/Man10AltCheck/config.yml` の `mysql` に既存DBの接続設定をコピーします。
3. 起動後、OPまたは `man10altcheck.admin` 権限を持つユーザーが `/altcheck <プレイヤー名またはUUID>` を実行します。コンソールからも利用できます。

初回起動時にPaperがKotlin標準ライブラリとMySQL Connector/Jをダウンロードするため、ネットワーク接続が必要です。Man10CommonLibsは不要です。

既存の `connection_log`（`uuid`, `ip`）を読み、名前での検索には `player_data`（`mcid`, `uuid`）を使います。テーブルの作成・変更・書き込みは一切行いません。接続履歴を記録している既存の仕組みはそのまま動かしてください。スコア、Thank/Fuck、ランキング、名前色、接続時間の集計は含みません。

結果は対象本人を含む、重複のないUUID一覧です。対象が過去に使ったIPと**直接一致**するアカウントのみ返し、候補の別IPからの連鎖検索はしません。同じ回線を共有している人も一致するため、同一人物を断定するものではありません。DB障害は検索失敗として表示されます。

## 他プラグインからのAPI利用

呼び出し側の `plugin.yml` に依存を宣言します。

```yaml
depend: [Man10AltCheck]
```

ビルド時はこのプラグインのjarを `libs` に置き、コンパイル用の依存を追加します（呼び出し側jarに同梱しないでください）。

```groovy
dependencies {
    compileOnly files('libs/Man10AltCheck-1.0.0.jar')
}
```

APIの型は `red.man10.man10altcheck.AltCheckApi` です。Man10AltCheckの有効化後にBukkitのサービスから取得します。旧 `red.man10.man10score.ScoreDatabase` とはパッケージ・取得方法が変わるため、呼び出し側の修正と再ビルドが必要です。

### Java

```java
import red.man10.man10altcheck.AltCheckApi;

AltCheckApi api = getServer().getServicesManager().load(AltCheckApi.class);
if (api == null) {
    throw new IllegalStateException("Man10AltCheck is not enabled");
}
api.getSubAccountAsync(player.getUniqueId()).whenComplete((accounts, error) -> {
    // このコールバックはDBワーカースレッドなどで実行されます。
    getServer().getScheduler().runTask(this, () -> {
        if (error != null) {
            getLogger().warning("サブアカウント検索に失敗しました");
            return;
        }
        getLogger().info("候補: " + accounts);
    });
});
```

### Kotlin

```kotlin
import red.man10.man10altcheck.AltCheckApi

val api = requireNotNull(server.servicesManager.load(AltCheckApi::class.java))
api.getSubAccountAsync(player.uniqueId).whenComplete { accounts, error ->
    server.scheduler.runTask(this, Runnable {
        if (error != null) {
            logger.warning("サブアカウント検索に失敗しました")
        } else {
            logger.info("候補: $accounts")
        }
    })
}
```

| メソッド | 戻り値 | 備考 |
| --- | --- | --- |
| `getSubAccount(UUID)` | `List<UUID>` | 同期DB検索。メインスレッドでは呼ばない |
| `getSubAccount(Player)` | `List<UUID>` | UUID版と同じ |
| `getSubAccountAsync(UUID)` | `CompletableFuture<List<UUID>>` | 推奨 |
| `getSubAccountAsync(Player)` | `CompletableFuture<List<UUID>>` | 呼び出し時にUUIDを取得 |

同期APIはDBエラー時に `SQLException`、無効化後は `IllegalStateException` を投げます。非同期APIはDBエラー、キュー満杯、無効化時にFutureを例外完了させます。空リストは一致する接続履歴がないことを表します。本人しか一致しなければ本人1件になります。プラグイン停止時は進行中・待機中のFutureも例外完了します。

コールバックからBukkitのプレイヤーやワールドを操作する場合は、呼び出し側プラグインのメインスレッドへ戻してください。呼び出し側の無効化時にはコールバックでタスクを登録しないようにしてください。`Player` 版は呼び出し時だけプレイヤーのUUIDを読み取ります。DBスレッドでPlayerオブジェクトを操作しません。

## ビルド・検証

Java 21を使用します。

```sh
bash ./gradlew clean build
```

H2のMySQL互換モードで直接IP一致、本人を含むこと、重複排除、連鎖除外、名前検索、SQLパラメータ、障害、非同期処理と停止処理を検証します。H2テストは実際のMySQL/Paperサーバーでの動作確認を代替しません。

Paperの仕様: [Java要件](https://docs.papermc.io/paper/getting-started/)、[plugin.ymlとlibraries](https://docs.papermc.io/paper/dev/plugin-yml/)。
