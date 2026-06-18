package com.stockwatcher.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class PersonalDataSchemaMigration implements CommandLineRunner {
    private final JdbcTemplate jdbcTemplate;

    public PersonalDataSchemaMigration(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(String... args) {
        dropIndexIfExists("stock_targets", "uk_stock_symbol");
        dropIndexIfExists("theme_watches", "uk_theme_name");
    }

    private void dropIndexIfExists(String tableName, String indexName) {
        Integer count = jdbcTemplate.queryForObject(
                """
                select count(*)
                from information_schema.statistics
                where table_schema = database()
                  and table_name = ?
                  and index_name = ?
                """,
                Integer.class,
                tableName,
                indexName
        );
        if (count != null && count > 0) {
            jdbcTemplate.execute("alter table " + tableName + " drop index " + indexName);
        }
    }
}
