package ua.edu.sumdu.personnel.ui;

import com.fasterxml.jackson.core.JacksonException;
import java.io.IOException;
import java.sql.SQLException;

public final class ErrorMessages {
    private ErrorMessages() { }
    public static String describe(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql) {
                String state = sql.getSQLState() == null ? "" : sql.getSQLState();
                return switch (state) {
                    case "28P01", "28000" -> "Неправильний логін або пароль PostgreSQL.";
                    case "3D000" -> "Базу даних не знайдено. Перевірте її назву.";
                    case "42P01", "42703" -> "Структура бази не відповідає застосунку. Виконайте database/01-schema.sql в окремій базі.";
                    case "23505" -> "Запис із такою назвою або ідентифікатором уже існує. Перевірте дані.";
                    case "23503" -> "Операцію заблоковано зв’язками. Спочатку переведіть працівників з підрозділу або оновіть дані.";
                    case "23514", "22003", "22001" -> "Значення не відповідають обмеженням бази. Перевірте поля форми.";
                    case "P0002" -> sql.getMessage();
                    case "40001", "40P01", "55P03" -> "Дані одночасно змінюються іншим користувачем. Оновіть список і повторіть дію.";
                    default -> state.startsWith("08") ? "Немає з’єднання з PostgreSQL. Перевірте сервер, порт і запуск бази."
                            : "Операцію з базою не виконано. Перевірте з’єднання та права користувача (код " + state + ").";
                };
            }
        }
        if (error instanceof JacksonException) return "Некоректний JSON або невідповідні поля. Використайте файл, створений експортом застосунку.";
        if (error instanceof IOException) return "Не вдалося прочитати або записати файл. Перевірте шлях і права доступу.";
        if (error instanceof IllegalArgumentException) return error.getMessage();
        return "Не вдалося завершити операцію. Оновіть дані й повторіть спробу.";
    }
}
