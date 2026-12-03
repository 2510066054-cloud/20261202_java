package chapter_01.section_01;
import java.util.ArrayList;
import com.sun.net.httpserver.HttpServer; // Java に備わっている HttpServer（ブラウザからの接続を受ける仕組み）を使います。
import java.net.InetSocketAddress; // 待ち受け先を指定するための部品を使います。
public class App { // App というクラス（処理をまとめる入れ物）を作ります。
    public static void main(String[] args) throws Exception { // main は最初に実行する処理です。エラーが起きたら Java に知らせます。
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0); // 8080 番のポート（接続の入り口）で待ち受けるサーバーを用意します。
        server.createContext("/", exchange -> { // アドレスの「/」に対応する処理です。exchange はブラウザとの1回のやり取りを表します。
            String path = exchange.getRequestURI().getPath(); // アドレスからパス（/hello などの部分）を取り出します。
            String message;
            if (path.equals("/hello")) { // パスが「/hello」と同じか調べます。
                String query = exchange.getRequestURI().getRawQuery(); // ★追加 URL の「?」より後ろの文字を取り出します。
                String name = query.substring(5); // ★追加 先頭の「name=」の5文字を飛ばして名前を取り出します。
                message = "こんにちは、" + name + "さん！"; // ★変更 「+」で名前と前後の文字をつなぎ、返事を作ります。
            } else if (path.equals("/bye")) { // パスが「/bye」と同じか調べます。
                message = "さようなら！";
            } else {
                message = "ページが見つかりません";
            }
            exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8"); // そのまま表示する文字であり、UTF-8（文字をデータに変える方式）を使うと伝えます。
            byte[] body = message.getBytes("UTF-8"); // 文字を UTF-8 で送信用のデータに変換します。
            exchange.sendResponseHeaders(200, body.length); // 200（正常に応答することを示す番号）と、送るデータの長さを伝えます。
            exchange.getResponseBody().write(body); // 変換したデータをブラウザに送ります。
            exchange.getResponseBody().close(); // データの送信を終えます。
        }); // 「/」に対応する処理の登録を終えます。
        server.start(); // ブラウザからの接続を待ち受け始めます。
        System.out.println("サーバー起動: http://localhost:8080 （止めるときは Ctrl+C）"); // ターミナル（文字で操作する画面）に起動メッセージを表示します。
    } // main の終わりです。
} // App クラスの終わりです。
