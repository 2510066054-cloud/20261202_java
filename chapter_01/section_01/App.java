import com.sun.net.httpserver.HttpExchange; // HTTP リクエストとレスポンスを扱う。
import com.sun.net.httpserver.HttpServer; // Java に備わっている Web サーバーの機能を使う。
import java.io.IOException; // ファイル操作で起きるエラーを扱う。
import java.net.InetSocketAddress; // 接続を受け付ける場所を指定するために使う。
import java.net.URLDecoder; // URL 用に変換された文字を元に戻す機能を使う。
import java.nio.charset.StandardCharsets; // UTF-8 を指定するために使う。
import java.nio.file.Files; // ファイルを読み書きする。
import java.nio.file.NoSuchFileException; // 保存ファイルがない場合を判定する。
import java.nio.file.Path; // 保存先のパスを指定する。
import java.sql.Connection; // SQLite との接続を扱う。
import java.sql.DriverManager; // JDBC ドライバーを通して接続する。
import java.sql.PreparedStatement; // 値を SQL 文と分けて渡す。
import java.sql.ResultSet; // SELECT で取得した行を読む。
import java.sql.SQLException; // データベース操作で起きるエラーを扱う。
import java.sql.Statement; // 固定の SQL 文を実行する。
import java.util.ArrayList; // 項目を順番に追加できる一覧を作るために使う。
import java.util.List; // 複数の項目を順番に扱うために使う。
import java.util.Comparator;
import java.text.Collator;
import java.util.Locale;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Matcher; // 復元した文字を置換結果にそのまま入れる。
import java.util.regex.Pattern; // 保存時に変換した文字を探す。
public class App { // App クラス（プログラムの処理をまとめる場所）を定義する。
    private static final String DATABASE_URL = "jdbc:sqlite:/Users/academia/academia/src/repo/20261202/chapter_01/section_01/todos.db"; // CSV と同じフォルダーに保存する。

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(DATABASE_URL);
    }

    private static void initializeDatabase() throws SQLException, IOException {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS todos ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "done INTEGER NOT NULL DEFAULT 0 CHECK (done IN (0, 1)), "
                + "title TEXT NOT NULL)");

            boolean hasDeadline = false;
            boolean hasCategory = false;
            boolean hasDaily = false;
            boolean hasDailyDate = false;
            try (ResultSet columns = statement.executeQuery("PRAGMA table_info(todos)")) {
                while (columns.next()) {
                    if (columns.getString("name").equals("deadline")) hasDeadline = true;
                    if (columns.getString("name").equals("category")) hasCategory = true;
                    if (columns.getString("name").equals("daily")) hasDaily = true;
                    if (columns.getString("name").equals("daily_date")) hasDailyDate = true;
                }
            }
            if (!hasDeadline) statement.executeUpdate("ALTER TABLE todos ADD COLUMN deadline TEXT");
            if (!hasCategory) statement.executeUpdate("ALTER TABLE todos ADD COLUMN category TEXT");
            if (!hasDaily) statement.executeUpdate("ALTER TABLE todos ADD COLUMN daily INTEGER NOT NULL DEFAULT 0");
            if (!hasDailyDate) statement.executeUpdate("ALTER TABLE todos ADD COLUMN daily_date TEXT");

            // 取り込み完了の印も同じトランザクションで保存する。
            boolean needsImport;
            try (ResultSet version = statement.executeQuery("PRAGMA user_version")) {
                needsImport = version.next() && version.getInt(1) == 0;
            }
            if (needsImport) {
                importCsv(connection);
                statement.executeUpdate("PRAGMA user_version = 1");
            }
            connection.commit();
        }
    }

    private static void importCsv(Connection connection) throws IOException, SQLException {
        List<String> lines;
        try {
            lines = Files.readAllLines(Path.of("/Users/academia/academia/src/repo/20261202/chapter_01/section_01/todos.csv"), StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            return;
        }

        // 旧アプリと同じ規則で引用符、改行、バックスラッシュを復元する。
        Pattern escapes = Pattern.compile("\\\\([\\\\rn])");
        String sql = "INSERT INTO todos (id, done, title) VALUES (?, ?, ?) ON CONFLICT(id) DO NOTHING";
        try (PreparedStatement insert = connection.prepareStatement(sql)) {
            for (String line : lines) {
                String[] columns = line.split(",", 3);
                if (columns.length != 3 || !(columns[1].equals("0") || columns[1].equals("1"))) {
                    throw new IOException("todos.csv の形式が不正です: " + line);
                }
                String title = columns[2];
                if (title.length() >= 2 && title.startsWith("\"") && title.endsWith("\"")) {
                    title = title.substring(1, title.length() - 1).replace("\"\"", "\"");
                }
                title = escapes.matcher(title).replaceAll(match -> Matcher.quoteReplacement(
                    match.group(1).replace("r", "\r").replace("n", "\n")));
                insert.setLong(1, Long.parseLong(columns[0]));
                insert.setInt(2, Integer.parseInt(columns[1]));
                insert.setString(3, title);
                insert.executeUpdate();
            }
        }
    }

    private static void addTodo(String title, String deadline, String category, boolean daily) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement insert = connection.prepareStatement("INSERT INTO todos (title, deadline, category, daily, daily_date) VALUES (?, ?, ?, ?, ?)")) {
            insert.setString(1, title);
            insert.setString(2, deadline.isEmpty() ? null : deadline);
            insert.setString(3, category.isEmpty() ? null : category);
            insert.setBoolean(4, daily);
            insert.setString(5, daily ? LocalDate.now().toString() : null);
            insert.executeUpdate();
        }
    }

    private static List<Todo> listTodos() throws SQLException {
        resetDailyTodos();
        List<Todo> todos = new ArrayList<>();
        try (Connection connection = connect();
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT id, done, title, deadline, category, daily FROM todos ORDER BY id")) {
            while (rows.next()) {
                Todo todo = new Todo(rows.getLong("id"), rows.getString("title"));
                todo.setDone(rows.getInt("done") == 1);
                todo.setDeadline(rows.getString("deadline"));
                todo.setCategory(rows.getString("category"));
                todo.setDaily(rows.getInt("daily") == 1);
                todos.add(todo);
            }
        }
        return todos;
    }

    private static void resetDailyTodos() throws SQLException {
        try (Connection connection = connect();
             PreparedStatement update = connection.prepareStatement(
                 "UPDATE todos SET done = 0, daily_date = ? WHERE daily = 1 AND (daily_date IS NULL OR daily_date < ?)")) {
            String todayDate = LocalDate.now().toString();
            update.setString(1, todayDate);
            update.setString(2, todayDate);
            update.executeUpdate();
        }
    }

    private static String escapeJson(String value) { // JSON の文字列内で特別な文字を変換する。
        StringBuilder result = new StringBuilder(); // 変換後の文字列を組み立てる。
        for (int i = 0; i < value.length(); i++) { // タイトルを1文字ずつ調べる。
            char ch = value.charAt(i); // 現在の文字を取り出す。
            if (ch == '"' || ch == '\\') { // 引用符とバックスラッシュを扱う。
                result.append('\\').append(ch); // 前にバックスラッシュを付ける。
            } else if (ch < 0x20 || Character.isSurrogate(ch)) { // 制御文字とサロゲートを扱う。
                result.append(String.format("\\u%04x", (int) ch)); // Unicode のエスケープに変換する。
            } else { // その他の文字を扱う。
                result.append(ch); // 文字をそのまま加える。
            } // 現在の文字の変換はここまで。
        } // 全文字の変換はここまで。
        return result.toString(); // 変換した文字列を返す。
    } // JSON 文字列の変換はここまで。

    private static String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String parameter(String query, String name) {
        if (query == null) return "";
        for (String part : query.split("&")) {
            String[] pair = part.split("=", 2);
            if (URLDecoder.decode(pair[0], StandardCharsets.UTF_8).equals(name)) {
                return pair.length == 2 ? URLDecoder.decode(pair[1], StandardCharsets.UTF_8) : "";
            }
        }
        return "";
    }

    private static boolean validDeadline(String value) {
        if (value.isEmpty()) return true;
        try {
            return LocalDate.parse(value).toString().equals(value);
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private static String categoryOptions(String selected) {
        String html = "";
        if (selected == null || selected.isEmpty()) {
            html += "<option value='' selected>未設定</option>";
        } else if (!List.of("仕事", "生活", "その他").contains(selected)) {
            html += "<option value='" + escapeHtml(selected) + "' selected>" + escapeHtml(selected) + "</option>";
        }
        for (String item : List.of("仕事", "生活", "その他")) {
            html += "<option value='" + item + "'" + (item.equals(selected) ? " selected" : "") + ">" + item + "</option>";
        }
        return html;
    }

    private static void changeTodo(String sql, String query) throws SQLException {
        if (query == null || !query.startsWith("id=") || query.length() <= 3) {
            return;
        }
        long id;
        try {
            id = Long.parseLong(query.substring(3));
        } catch (NumberFormatException e) {
            return;
        }
        try (Connection connection = connect(); PreparedStatement change = connection.prepareStatement(sql)) {
            change.setLong(1, id);
            change.executeUpdate();
        }
    }

    public static void main(String[] args) throws Exception { // 最初に実行される処理。問題が起きたら Java に知らせる。
        initializeDatabase(); // テーブルを用意して、初回だけ旧 CSV を取り込む。
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0); // ポート（接続の受付番号）8080 で待ち受けるサーバーを用意する。
        server.createContext("/api/todos", exchange -> { // Todo 一覧の API を用意する。
            if (!exchange.getRequestURI().getPath().equals("/api/todos")) { // 指定されたパスを確認する。
                exchange.sendResponseHeaders(404, -1); // 別のパスには 404 を返す。
            } else if (!exchange.getRequestMethod().equals("GET")) { // GET 以外の操作を確認する。
                exchange.getResponseHeaders().set("Allow", "GET"); // 使用できる操作を伝える。
                exchange.sendResponseHeaders(405, -1); // GET 以外には 405 を返す。
            } else { // GET で一覧を要求された場合を扱う。
                try { // SQLite から一覧を取得する。
                    StringBuilder json = new StringBuilder("["); // JSON の配列を作り始める。
                    for (Todo todo : listTodos()) { // Todo を1件ずつ JSON に変換する。
                        if (json.length() > 1) json.append(','); // 2件目以降の前にカンマを付ける。
                        json.append("{\"title\":\"").append(escapeJson(todo.getTitle())); // エスケープしたタイトルを加える。
                        json.append("\",\"done\":").append(todo.isDone()).append('}'); // 完了状態を加える。
                    } // 全件の変換はここまで。
                    byte[] body = json.append(']').toString().getBytes(StandardCharsets.UTF_8); // 配列を閉じて UTF-8 に変換する。
                    exchange.getResponseHeaders().set("Content-Type", "application/json"); // JSON の種類を伝える。
                    exchange.sendResponseHeaders(200, body.length); // 正常応答とデータの長さを伝える。
                    exchange.getResponseBody().write(body); // JSON を送信する。
                } catch (SQLException e) { // 一覧を取得できなかった場合を扱う。
                    System.err.println("SQLite の操作に失敗しました: " + e.getMessage()); // エラーを記録する。
                    exchange.sendResponseHeaders(500, -1); // サーバーエラーを返す。
                } // 一覧取得の処理はここまで。
            } // リクエストの判定はここまで。
            exchange.close(); // 応答を終える。
        }); // API の処理はここまで。
        server.createContext("/", exchange -> {
            try {
                handleRequest(exchange);
            } catch (SQLException e) {
                System.err.println("SQLite の操作に失敗しました: " + e.getMessage());
                byte[] error = "データベースの操作に失敗しました。".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(500, error.length);
                try (var response = exchange.getResponseBody()) {
                    response.write(error);
                }
            }
        }); // アクセスを受けたときの処理はここまで。
        server.start(); // サーバーを起動して、接続の待ち受けを始める。
        System.out.println("サーバー起動: http://localhost:8080 （止めるときは Ctrl+C）"); // ターミナル（文字で操作する画面）に起動を知らせる。
    } // 最初に実行される処理はここまで。

    private static void handleRequest(HttpExchange exchange) throws IOException, SQLException {
        resetDailyTodos(); // 日付が変わった毎日の Todo を未完了に戻す。
        String path = exchange.getRequestURI().getPath(); // アクセスされたパス（URL の /hello などの部分）を取り出す。
        String method = exchange.getRequestMethod(); // 開く操作（GET）か送信する操作（POST）かを取り出す。
        String message;
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8"); // 普通の文字として UTF-8（日本語も扱える文字の変換ルール）で読むように伝える。
        if (path.equals("/add") && method.equals("POST")) { // 追加フォームから「/add」に送信されたときの処理。
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8); // 送られてきた中身を UTF-8 の文字として読み取る。
            String title = parameter(body, "todo");
            String deadline = parameter(body, "deadline");
            String category = parameter(body, "category").trim();
            boolean daily = parameter(body, "daily").equals("1");
            if (!title.isEmpty() && validDeadline(deadline)) {
                addTodo(title, deadline, category, daily); // 締め切りとカテゴリを一緒に登録する。
            } // 入力が空でない場合の処理はここまで。
            exchange.getResponseHeaders().set("Location", "/"); // ブラウザに戻り先を伝える。
            exchange.sendResponseHeaders(303, -1); // 303（戻り先を開き直す指示）を返す。
            exchange.close(); // 返事の送信を終える。
            return; // このアクセスの処理を終える。
        } else if (path.equals("/done") && method.equals("GET")) { // ★追加 「完了」リンクを開いたときの処理。
            changeTodo("UPDATE todos SET done = 1 - done WHERE id = ?", exchange.getRequestURI().getQuery()); // 完了と未完了を切り替える。
            exchange.getResponseHeaders().set("Location", "/"); // ★追加 ブラウザに戻り先を伝える。
            exchange.sendResponseHeaders(303, -1); // ★追加 303（戻り先を開き直す指示）を返す。
            exchange.close(); // ★追加 返事の送信を終える。
            return; // ★追加 このアクセスの処理を終える。
        } else if (path.equals("/edit") && method.equals("POST")) {
            String idText = parameter(exchange.getRequestURI().getRawQuery(), "id");
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String title = parameter(body, "title");
            String deadline = parameter(body, "deadline");
            String category = parameter(body, "category").trim();
            boolean hasDeadline = java.util.Arrays.stream(body.split("&"))
                .anyMatch(part -> part.equals("deadline") || part.startsWith("deadline="));
            boolean hasCategory = java.util.Arrays.stream(body.split("&"))
                .anyMatch(part -> part.equals("category") || part.startsWith("category="));
            boolean hasDaily = parameter(body, "daily_present").equals("1");
            boolean daily = parameter(body, "daily").equals("1");
            try {
                long id = Long.parseLong(idText);
                if (!title.isEmpty() && validDeadline(deadline)) {
                    try (Connection connection = connect();
                         PreparedStatement update = connection.prepareStatement("UPDATE todos SET title = ?, deadline = CASE WHEN ? THEN ? ELSE deadline END, category = CASE WHEN ? THEN ? ELSE category END, daily_date = CASE WHEN ? AND ? AND daily = 0 THEN ? WHEN ? AND NOT ? THEN NULL ELSE daily_date END, daily = CASE WHEN ? THEN ? ELSE daily END WHERE id = ?")) {
                        update.setString(1, title);
                        update.setBoolean(2, hasDeadline);
                        update.setString(3, deadline.isEmpty() ? null : deadline);
                        update.setBoolean(4, hasCategory);
                        update.setString(5, category.isEmpty() ? null : category);
                        update.setBoolean(6, hasDaily);
                        update.setBoolean(7, daily);
                        update.setString(8, LocalDate.now().toString());
                        update.setBoolean(9, hasDaily);
                        update.setBoolean(10, daily);
                        update.setBoolean(11, hasDaily);
                        update.setBoolean(12, daily);
                        update.setLong(13, id);
                        update.executeUpdate();
                    }
                }
            } catch (NumberFormatException e) {
                // 番号が不正な場合は変更しない。
            }
            exchange.getResponseHeaders().set("Location", "/");
            exchange.sendResponseHeaders(303, -1);
            exchange.close();
            return;
        } else if (path.equals("/delete-completed") && method.equals("POST")) {
            try (Connection connection = connect(); Statement statement = connection.createStatement()) {
                statement.executeUpdate("DELETE FROM todos WHERE done = 1");
            }
            exchange.getResponseHeaders().set("Location", "/");
            exchange.sendResponseHeaders(303, -1);
            exchange.close();
            return;
        } else if (path.equals("/delete") && method.equals("GET")) { // ★追加 「削除」リンクを開いたときの処理。
            changeTodo("DELETE FROM todos WHERE id = ?", exchange.getRequestURI().getQuery()); // SQLite から指定した Todo を削除する。
            exchange.getResponseHeaders().set("Location", "/"); // ★追加 ブラウザに戻り先を伝える。
            exchange.sendResponseHeaders(303, -1); // ★追加 303（戻り先を開き直す指示）を返す。
            exchange.close(); // ★追加 返事の送信を終える。
            return; // ★追加 このアクセスの処理を終える。
        } else if (path.equals("/")) { // 最初のページに入力フォームと一覧を表示する。
            String html = "<!doctype html><html lang='ja'><head>";
            html += "<meta charset='UTF-8'><meta name='viewport' content='width=device-width, initial-scale=1'>";
            html += "<title>わたしのTodo</title>";
            html += "<style>";
            html += "* { box-sizing: border-box; } body { max-width: 760px; margin: 0 auto; padding: 48px 24px 80px; font-family: -apple-system, BlinkMacSystemFont, 'Hiragino Kaku Gothic ProN', sans-serif; color: #493a30; background: #f6f2eb; line-height: 1.6; }";
            html += "h1 { font-size: 2rem; letter-spacing: .02em; margin: 0 0 24px; } form { margin: 0; } input, select, button { font: inherit; }";
            html += "input, select { color: inherit; background: #fffdf9; border: 1px solid #d9ccbd; border-radius: 9px; padding: 10px 12px; min-width: 0; } button, summary { cursor: pointer; font: inherit; } button { border: 1px solid #d7c7b4; border-radius: 9px; padding: 10px 14px; background: #fffaf2; color: #594333; } button:hover, summary:hover { background: #f1e5d5; } :focus-visible { outline: 3px solid #a56f42; outline-offset: 2px; }";
            html += ".add { display: flex; flex-wrap: wrap; gap: 10px; padding: 18px; background: #eee4d6; border-radius: 14px; } .add > input { flex: 1; min-width: 180px; } .add label, .edit label { display: flex; align-items: center; gap: 8px; font-size: .9rem; } .add button { background: #79553a; color: white; border-color: #79553a; font-weight: 600; } .add button:hover { background: #64442f; }";
            html += ".progress { margin: 24px 0; color: #725e50; font-size: .95rem; } progress { display: block; width: 100%; height: 8px; margin-top: 8px; accent-color: #a77c59; }";
            html += ".filters { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; margin: 24px 0 16px; } .filters label { display: flex; align-items: center; gap: 8px; font-size: .9rem; }";
            html += "ul { list-style: none; padding: 0; margin: 0; } li { background: #fffdf9; border: 1px solid #eadfd1; border-radius: 14px; padding: 18px; margin: 10px 0; box-shadow: 0 3px 12px rgba(91, 68, 49, .05); overflow-wrap: anywhere; } .todo-title { font-weight: 600; font-size: 1.05rem; } .done .todo-title { color: #988a7d; }";
            html += ".meta { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 10px; min-height: 28px; } .badge { display: inline-flex; align-items: center; gap: 6px; padding: 3px 10px; border-radius: 999px; background: #f3e9db; color: #725945; font-size: .85rem; } .badge-icon { font-size: 1rem; }";
            html += ".sr-only { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0, 0, 0, 0); white-space: nowrap; border: 0; }";
            html += ".actions { display: grid; grid-template-columns: 132px 88px 72px; gap: 8px; align-items: start; margin-top: 14px; } .actions button, .actions summary, .delete { display: block; width: 100%; min-height: 44px; text-align: center; } summary { cursor: pointer; border: 1px solid #d7c7b4; border-radius: 9px; padding: 9px 14px; background: #fffaf2; list-style: none; } summary::-webkit-details-marker { display: none; } .delete { border: 1px solid #d7c7b4; border-radius: 9px; padding: 9px 10px; background: #fffaf2; color: #79553a; text-decoration: none; } .delete:hover { background: #f1e5d5; } .edit { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 10px; } .edit > input { flex: 1; min-width: 100px; }";
            html += ".card-row { display: flex; align-items: flex-start; gap: 12px; } .card-content { flex: 1; min-width: 0; } .todo-title { display: block; font-size: 1.1rem; } .done .todo-title { text-decoration: line-through; } .check { width: 28px; height: 28px; min-height: 28px; margin: 1px 0 0; padding: 0; border: 2px solid #a98b72; border-radius: 50%; background: transparent; color: #fff; line-height: 24px; font-weight: bold; } .done .check { background: #8b745e; border-color: #8b745e; } .actions { display: flex; gap: 8px; margin: 0; } .actions button, .actions .delete { width: auto; min-height: 38px; padding: 6px 12px; font-size: .9rem; } .badge.work { background: #e5edf1; color: #425e70; } .badge.life { background: #e7eee4; color: #4e6950; } .badge.urgent { background: #f5dfd2; color: #824530; } .badge.urgent.done-date { background: #f3e9db; color: #725945; }";
            html += "li.overdue { background: #fff0ed; border-color: #dca397; } .overdue-label { color: #9a3b30; font-weight: 600; font-size: .85rem; }";
            html += ".today { margin: 32px 0; padding: 20px; border-radius: 14px; background: #eee4d6; } .today h2 { margin: 0 0 12px; font-size: 1.2rem; } .today p { margin: 0; color: #725e50; } .today li { display: flex; align-items: center; gap: 12px; padding: 12px; margin: 8px 0; }";
            html += "@media (max-width: 520px) { body { padding: 28px 16px 60px; } h1 { font-size: 1.6rem; } .add, .edit { flex-direction: column; } .add label, .edit label { flex-wrap: wrap; } .add button { width: 100%; } .filters label { flex: 1 1 180px; } .filters select { flex: 1; } .card-row { flex-wrap: wrap; } .card-content { flex: 1 1 calc(100% - 40px); } .actions { margin-left: 40px; } }";
            html += "</style></head><body>";
            html += "<h1>わたしのTodo</h1>";
            html += "<form class='add' method='post' action='/add'>"; // 入力を「/add」に送るフォームを始める。
            html += "<input name='todo' aria-label='やること'><label>カテゴリ <select name='category'>" + categoryOptions("その他") + "</select></label><label>締め切り <input type='date' name='deadline'></label><label><input type='checkbox' name='daily' value='1'> 毎日繰り返す</label><button>追加</button></form>";
            List<Todo> todos = listTodos(); // 表示する Todo を SQLite から取得する。
            long completed = todos.stream().filter(Todo::isDone).count();
            html += "<div class='progress'>" + todos.size() + "件中" + completed + "件 完了<progress max='" + Math.max(1, todos.size()) + "' value='" + completed + "' aria-label='Todoの完了状況'></progress></div>";
            List<Todo> todayTodos = new ArrayList<>();
            String todayDate = LocalDate.now().toString();
            for (Todo todo : todos) {
                if (!todo.isDone() && (todo.isDaily() || todayDate.equals(todo.getDeadline()))) {
                    todayTodos.add(todo);
                }
            }
            html += "<section class='today'><h2>今日やること</h2>";
            if (todayTodos.isEmpty()) {
                html += "<p>今日やることはありません</p>";
            } else {
                html += "<ul>";
                for (Todo todo : todayTodos) {
                    html += "<li><form method='get' action='/done'><input type='hidden' name='id' value='" + todo.getId() + "'><button class='check' aria-label='完了にする: " + escapeHtml(todo.getTitle()) + "' title='完了にする'></button></form><span>" + escapeHtml(todo.getTitle()) + "</span></li>";
                }
                html += "</ul>";
            }
            html += "</section>";
            String filter = parameter(exchange.getRequestURI().getRawQuery(), "filter");
            String sort = parameter(exchange.getRequestURI().getRawQuery(), "sort");
            String keyword = parameter(exchange.getRequestURI().getRawQuery(), "keyword");
            String category = parameter(exchange.getRequestURI().getRawQuery(), "category");
            boolean deadlineOnly = parameter(exchange.getRequestURI().getRawQuery(), "deadlineOnly").equals("1");
            html += "<form class='filters' method='get' action='/'>";
            html += "<label>検索 <input type='search' name='keyword' value='" + escapeHtml(keyword) + "' placeholder='キーワード'></label>";
            html += "<label>カテゴリ <select name='category'><option value=''>すべて</option>";
            java.util.Set<String> categories = new java.util.LinkedHashSet<>(List.of("仕事", "生活", "その他"));
            for (Todo todo : todos) {
                if (todo.getCategory() != null && !todo.getCategory().isEmpty()) categories.add(todo.getCategory());
            }
            for (String item : categories) {
                html += "<option value='" + escapeHtml(item) + "'" + (category.equals(item) ? " selected" : "") + ">" + escapeHtml(item) + "</option>";
            }
            html += "</select></label>";
            html += "<label>表示 <select name='filter'>";
            html += "<option value='all'" + (filter.equals("all") || filter.isEmpty() ? " selected" : "") + ">全部</option>";
            html += "<option value='open'" + (filter.equals("open") ? " selected" : "") + ">未完了だけ</option>";
            html += "<option value='done'" + (filter.equals("done") ? " selected" : "") + ">完了だけ</option></select></label>";
            html += "<label><input type='checkbox' name='deadlineOnly' value='1'" + (deadlineOnly ? " checked" : "") + ">締め切りあり</label>";
            html += "<label>並び順 <select name='sort'>";
            html += "<option value='new'" + (!sort.equals("name") && !sort.equals("deadline") ? " selected" : "") + ">新しい順</option>";
            html += "<option value='name'" + (sort.equals("name") ? " selected" : "") + ">名前順</option>";
            html += "<option value='deadline'" + (sort.equals("deadline") ? " selected" : "") + ">締め切り順</option></select></label>";
            html += "<button>表示する</button></form>";
            if (completed > 0) {
                html += "<form method='post' action='/delete-completed'><button>完了済みを一括削除</button></form>";
            }
            if (sort.equals("name")) {
                Collator collator = Collator.getInstance(Locale.JAPANESE);
                todos.sort(Comparator.comparing(Todo::getTitle, collator).thenComparingLong(Todo::getId));
            } else if (sort.equals("deadline")) {
                todos.sort(Comparator.comparing(
                    (Todo todo) -> todo.getDeadline() == null || todo.getDeadline().isEmpty() ? null : todo.getDeadline(),
                    Comparator.nullsLast(Comparator.naturalOrder())).thenComparingLong(Todo::getId));
            } else {
                todos.sort(Comparator.comparingLong(Todo::getId).reversed());
            }
            todos.sort(Comparator.comparing(Todo::isDone)); // 未完了を先にし、それぞれの並び順を保つ。
            List<Todo> visible = new ArrayList<>();
            for (Todo todo : todos) {
                if ((filter.equals("open") && todo.isDone()) || (filter.equals("done") && !todo.isDone())) continue;
                if (!todo.getTitle().toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT))) continue;
                if (!category.isEmpty() && !category.equals(todo.getCategory())) continue;
                if (deadlineOnly && (todo.getDeadline() == null || todo.getDeadline().isEmpty())) continue;
                visible.add(todo);
            }
            if (visible.isEmpty()) {
                html += todos.isEmpty() ? "<p>やることは、いまゼロです</p>" : "<p>該当するやることはありません</p>";
            } else {
                html += "<ul>"; // ブラウザで表示する箇条書きを始める。
                for (Todo todo : visible) { // ★変更 一覧から Todo を1件ずつ取り出す。
                    boolean overdue = false;
                    boolean urgent = false;
                    if (!todo.isDone() && todo.getDeadline() != null && !todo.getDeadline().isEmpty()) {
                        try {
                            LocalDate date = LocalDate.parse(todo.getDeadline());
                            LocalDate today = LocalDate.now();
                            overdue = date.isBefore(today);
                            urgent = !date.isAfter(today.plusDays(3));
                        } catch (DateTimeParseException e) {
                            // 日付以外の文字はそのまま表示する。
                        }
                    }
                    html += "<li" + (todo.isDone() ? " class='done'" : overdue ? " class='overdue'" : "") + "><div class='card-row'>";
                    html += "<form method='get' action='/done'><input type='hidden' name='id' value='" + todo.getId() + "'><button class='check' aria-label='" + (todo.isDone() ? "未完了に戻す: " : "完了にする: ") + escapeHtml(todo.getTitle()) + "' title='" + (todo.isDone() ? "未完了に戻す" : "完了にする") + "'>" + (todo.isDone() ? "✓" : "") + "</button></form>";
                    html += "<div class='card-content'><span class='todo-title'>" + escapeHtml(todo.getTitle()) + "</span><div class='meta'>";
                    if (todo.isDaily()) html += "<span class='badge'>↻ 毎日</span>";
                    if (todo.getCategory() != null && !todo.getCategory().isEmpty()) {
                        String color = todo.getCategory().equals("仕事") ? " work" : todo.getCategory().equals("生活") ? " life" : "";
                        html += "<span class='badge" + color + "'><span class='badge-icon' aria-hidden='true'>🏷</span><span class='sr-only'>カテゴリ: </span>" + escapeHtml(todo.getCategory()) + "</span>";
                    }
                    if (todo.getDeadline() != null && !todo.getDeadline().isEmpty()) {
                        html += "<span class='badge" + (urgent ? " urgent" : "") + "'><span class='badge-icon' aria-hidden='true'>📅</span><span class='sr-only'>締め切り: </span>" + escapeHtml(todo.getDeadline()) + "</span>";
                    }
                    if (overdue) html += "<span class='overdue-label'>期限切れ</span>";
                    html += "</div></div><div class='actions'>";
                    html += "<button type='button' aria-expanded='false' aria-controls='edit-" + todo.getId() + "' onclick=\"const form=document.getElementById(this.getAttribute('aria-controls')); form.hidden=!form.hidden; this.setAttribute('aria-expanded', !form.hidden);\">変更</button>";
                    html += "<a class='delete' href='/delete?id=" + todo.getId() + "'>削除</a></div></div>";
                    html += "<div id='edit-" + todo.getId() + "' hidden><form class='edit' method='post' action='/edit?id=" + todo.getId() + "'><input name='title' aria-label='やることの名前' value='" + escapeHtml(todo.getTitle()) + "' required><label>カテゴリ <select name='category'>" + categoryOptions(todo.getCategory()) + "</select></label><label>締め切り <input type='date' name='deadline' value='" + escapeHtml(todo.getDeadline() == null ? "" : todo.getDeadline()) + "'></label><input type='hidden' name='daily_present' value='1'><label><input type='checkbox' name='daily' value='1'" + (todo.isDaily() ? " checked" : "") + "> 毎日繰り返す</label><button>保存</button></form></div></li>";
                } // 一覧を順に読む処理はここまで。
                html += "</ul>"; // 箇条書きを閉じる。
            }
            html += "</body></html>";
            message = html; // 入力フォームと箇条書きを返す内容にする。
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8"); // ブラウザに UTF-8 の HTML として表示するように伝える。
        } else { // ★変更 「/add」への送信と「/」以外はここで受ける。
            message = "ページが見つかりません";
        }
        byte[] body = message.getBytes("UTF-8"); // 文字を UTF-8 で送信用のデータに変える。
        exchange.sendResponseHeaders(200, body.length); // 200（正常に応答できたことを示す番号）とデータの長さを伝える。
        exchange.getResponseBody().write(body); // 用意したデータをブラウザに送る。
        exchange.getResponseBody().close(); // データの送信を終える。
    }
} // App クラスはここまで。

class Todo { // ★変更 1 件分の Todo の情報をまとめる。
    private final long id; // 作ったときに決める番号。
    private final String title; // ★変更 作ったときに決めるやることの内容。
    private boolean done; // ★変更 終わったかどうかを入れる。
    private String deadline; // 締め切り日。未設定の場合は null。
    private String category; // カテゴリ。未設定の場合は null。
    private boolean daily; // 毎日繰り返すかどうか。

    Todo(long id, String title) { // Todo を作るときに番号と内容を受け取る。
        this.id = id; // ★変更 受け取った番号を保存する。
        this.title = title; // ★変更 受け取った内容を保存する。
        this.done = false; // ★変更 新しい Todo は未完了から始める。
    } // ★変更 Todo を作るときの処理はここまで。

    long getId() { // 番号を読み出す。
        return id; // ★変更 保存した番号を返す。
    } // ★変更 番号を読み出す処理はここまで。

    String getTitle() { // ★変更 やることの内容を読み出す。
        return title; // ★変更 保存した内容を返す。
    } // ★変更 内容を読み出す処理はここまで。

    boolean isDone() { // ★変更 終わったかどうかを読み出す。
        return done; // ★変更 保存した完了状態を返す。
    } // ★変更 完了状態を読み出す処理はここまで。

    String getDeadline() {
        return deadline;
    }

    void setDeadline(String deadline) {
        this.deadline = deadline;
    }

    String getCategory() {
        return category;
    }

    void setCategory(String category) {
        this.category = category;
    }

    boolean isDaily() {
        return daily;
    }

    void setDaily(boolean daily) {
        this.daily = daily;
    }

    void setDone(boolean done) { // ★変更 新しい完了状態を受け取る。
        this.done = done; // ★変更 受け取った状態に書き換える。
    } // ★変更 完了状態を書き換える処理はここまで。
} // ★変更 Todo クラスはここまで。
