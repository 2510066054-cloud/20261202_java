package chapter_01.section_01;

import java.util.ArrayList;
public class Items { // Items というクラス（処理をまとめる入れ物）を作ります。
    public static void main(String[] args) { // main はプログラムが最初に実行する処理です。
        String[] todos = { // String[] は文字列（文字の並び）の配列（値を順番に並べたもの）です。
            "牛乳を買う", // 最初の Todo（やること）です。
            "卵を買う", // 次の Todo です。
            "パンを買う" // 最後の Todo です。
        }; // 配列を閉じ、todos という変数（値を入れる場所）への代入を終えます。
        for (int i = 0; i < todos.length; i++) { // for は処理を繰り返します。整数（小数点のない数）の i を 0 から始め、todos.length（件数）より小さい間、1 回ごとに 1 増やします。
            String title = todos[i]; // todos[i] で位置 i の Todo を取り出します。最初の位置は 0 です。
            String html = "<li>" + title + "</li>"; // + で文字列をつなぎ、HTML（ウェブページを書くための形式）の箇条書き項目を作ります。
            System.out.println(html); // ターミナル（文字で操作する画面）に表示して改行します。
        } // for で繰り返す処理の終わりです。
    } // main の終わりです。
} // Items クラスの終わりです。
