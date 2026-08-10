package com.payledger.repository;

import com.payledger.entity.Transaction;
import com.payledger.entity.Wallet;
import com.payledger.entity.User;
import com.payledger.enums.TransactionStatus;
import jakarta.persistence.criteria.*;
import org.springframework.data.jpa.domain.Specification;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class TransactionSpecifications {

    private TransactionSpecifications() {}

    /**
     * Builds a Specification for user-scoped transaction queries.
     * All parameters are optional — null values are simply omitted from the WHERE clause.
     */
    public static Specification<Transaction> forUser(
            UUID userId,
            TransactionStatus status,
            LocalDateTime fromDate,
            LocalDateTime toDate,
            String search) {

        return (root, query, cb) -> {
            // Always JOIN FETCH wallets and users so mapToResponse never hits LazyInitializationException
            if (Long.class != query.getResultType()) {
                // Fetch joins only for the data query, not the count query
                root.fetch("fromWallet", JoinType.INNER).fetch("user", JoinType.INNER);
                root.fetch("toWallet", JoinType.INNER).fetch("user", JoinType.INNER);
            }

            Join<Transaction, Wallet> fw = root.join("fromWallet", JoinType.INNER);
            Join<Transaction, Wallet> tw = root.join("toWallet", JoinType.INNER);
            Join<Wallet, User> fu = fw.join("user", JoinType.INNER);
            Join<Wallet, User> tu = tw.join("user", JoinType.INNER);

            List<Predicate> predicates = new ArrayList<>();

            // User scope: sender OR receiver
            predicates.add(cb.or(
                    cb.equal(fw.get("user").get("id"), userId),
                    cb.equal(tw.get("user").get("id"), userId)
            ));

            applyCommonFilters(predicates, cb, root, fu, tu, status, fromDate, toDate, search);

            query.orderBy(cb.desc(root.get("createdAt")));
            query.distinct(true);

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * Builds a Specification for admin-scoped transaction queries (all transactions).
     */
    public static Specification<Transaction> forAdmin(
            TransactionStatus status,
            LocalDateTime fromDate,
            LocalDateTime toDate,
            String search) {

        return (root, query, cb) -> {
            if (Long.class != query.getResultType()) {
                root.fetch("fromWallet", JoinType.INNER).fetch("user", JoinType.INNER);
                root.fetch("toWallet", JoinType.INNER).fetch("user", JoinType.INNER);
            }

            Join<Transaction, Wallet> fw = root.join("fromWallet", JoinType.INNER);
            Join<Transaction, Wallet> tw = root.join("toWallet", JoinType.INNER);
            Join<Wallet, User> fu = fw.join("user", JoinType.INNER);
            Join<Wallet, User> tu = tw.join("user", JoinType.INNER);

            List<Predicate> predicates = new ArrayList<>();

            applyCommonFilters(predicates, cb, root, fu, tu, status, fromDate, toDate, search);

            query.orderBy(cb.desc(root.get("createdAt")));
            query.distinct(true);

            return predicates.isEmpty()
                    ? cb.conjunction()
                    : cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static void applyCommonFilters(
            List<Predicate> predicates,
            CriteriaBuilder cb,
            Root<Transaction> root,
            Join<Wallet, User> fu,
            Join<Wallet, User> tu,
            TransactionStatus status,
            LocalDateTime fromDate,
            LocalDateTime toDate,
            String search) {

        if (status != null) {
            predicates.add(cb.equal(root.get("status"), status));
        }
        if (fromDate != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), fromDate));
        }
        if (toDate != null) {
            predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), toDate));
        }
        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.toLowerCase() + "%";
            predicates.add(cb.or(
                    cb.like(cb.lower(fu.get("email")), pattern),
                    cb.like(cb.lower(tu.get("email")), pattern),
                    cb.like(cb.lower(root.get("id").as(String.class)), pattern)
            ));
        }
    }
}
