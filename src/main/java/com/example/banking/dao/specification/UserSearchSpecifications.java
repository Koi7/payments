package com.example.banking.dao.specification;

import com.example.banking.dao.entity.EmailData;
import com.example.banking.dao.entity.PhoneData;
import com.example.banking.dao.entity.User;
import org.springframework.data.jpa.domain.Specification;

import javax.persistence.criteria.Root;
import javax.persistence.criteria.Subquery;
import java.time.LocalDate;

/**
 * Составные фильтры для поиска пользователей.
 *
 * <p>Контакты сопоставляются через подзапросы {@code exists}, чтобы
 * соединение двух коллекций не создавало дубликаты строк. Фильтр по имени
 * представляет собой регистрозависимый префикс; символы {@code %}, {@code _}
 * и {@code \} экранируются, как требует литерал {@code LIKE 'text%'} из
 * задания.</p>
 */
public final class UserSearchSpecifications {

    private UserSearchSpecifications() {
    }

    public static Specification<User> nameStartsWith(String prefix) {
        return (root, query, cb) -> {
            String pattern = escapeLike(prefix) + "%";
            return cb.like(root.get("name"), pattern, '\\');
        };
    }

    public static Specification<User> dateOfBirthAfter(LocalDate date) {
        return (root, query, cb) -> cb.greaterThan(root.get("dateOfBirth"), date);
    }

    public static Specification<User> hasEmail(String email) {
        return (root, query, cb) -> {
            Subquery<Long> subquery = query.subquery(Long.class);
            Root<EmailData> emailRoot = subquery.from(EmailData.class);
            subquery.select(emailRoot.get("id"))
                    .where(cb.equal(emailRoot.get("userId"), root.get("id")),
                            cb.equal(emailRoot.get("email"), email));
            return cb.exists(subquery);
        };
    }

    public static Specification<User> hasPhone(String phone) {
        return (root, query, cb) -> {
            Subquery<Long> subquery = query.subquery(Long.class);
            Root<PhoneData> phoneRoot = subquery.from(PhoneData.class);
            subquery.select(phoneRoot.get("id"))
                    .where(cb.equal(phoneRoot.get("userId"), root.get("id")),
                            cb.equal(phoneRoot.get("phone"), phone));
            return cb.exists(subquery);
        };
    }

    private static String escapeLike(String value) {
        StringBuilder escaped = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            if (current == '\\' || current == '%' || current == '_') {
                escaped.append('\\');
            }
            escaped.append(current);
        }
        return escaped.toString();
    }
}
