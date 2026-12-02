package chapter_01.section_01;

import java.util.ArrayList;
import java.util.List; // Java が用意している List（値を順番に並べて持つ入れ物）を使えるようにします。
public class Main { // Main はファイル名と同じ名前のクラス（処理をまとめる入れ物）です。
    public static void main(String[] args) { // main はプログラムが最初に実行する処理です。
        List<Todo> todos = List.of( // List<Todo> は Todo（やること）を順番に並べて持ちます。List.of で一覧を作ります。
            new Todo("牛乳を買う", false), // false は「まだ済んでいない」を表します。
            new Todo("ゴミを出す", true) // true は「済んだ」を表します。
        ); // Todo の一覧を作り終えます。
        for (Todo todo : todos) { // for は処理を繰り返します。todos から順番に1件ずつ取り出して todo に入れます。
            System.out.println(todo.toItem()); // toItem() が作った文字列をターミナル（文字で操作する画面）に1行表示します。
        } // 繰り返す処理の終わりです。
    } // main の終わりです。
} // Main クラスの終わりです。
class Todo { // Todo クラスは、やること1件分のデータと処理をまとめます。
    private final String title; // String は文字列（文字の並び）です。title にやることの名前を保存します。
    private final boolean done; // boolean は true か false を表す型（値の種類）です。done に済んだかどうかを保存します。
    Todo(String title, boolean done) { // コンストラクター（new で1件作るときの処理）が名前と完了状態を受け取ります。
        this.title = title; // this.title は、今作っている Todo 自身の名前です。受け取った名前を保存します。
        this.done = done; // 今作っている Todo に、受け取った完了状態を保存します。
    } // 1件分のデータを準備する処理の終わりです。
    String toItem() { // メソッド（名前を付けた処理）toItem は、Todo 1件を文字列1行に変えます。
        if (done) { // if は条件を調べます。done が true のときに次の行を実行します。
            return "<li>[済] " + title + "</li>"; // return は処理の結果を返します。済んだ場合はタイトルの前に [済] を付けます。
        } // 済んだ場合の処理の終わりです。
        return "<li>" + title + "</li>"; // まだ済んでいない場合は、+ でタイトルと前後の文字をつないで返します。
    } // toItem の終わりです。
} // Todo クラスの終わりです。
