package chapter_01.section_01;

import java.util.ArrayList;
public class Item { // Item というクラス（処理をまとめる入れ物）を作ります。
    public static void main(String[] args) { // main はプログラムが最初に実行する処理です。
        String title = "牛乳を買う"; // String は文字列（文字の並び）を表す型（値の種類）です。title という変数（値を入れる場所）に文字列を入れます。
        String html = "<li>" + title + "</li>"; // + で文字列をつなぎ、HTML（ウェブページを書くための形式）の箇条書き項目を1行分作ります。
        System.out.println(html); // ターミナル（文字で操作する画面）に html の中身を表示し、改行します。
    } // main の終わりです。
} // Item クラスの終わりです。
