/*
 * Copyright (c) 2026. Arquitectura de Sistemas, DISC, UCN, Antofagasta.
 */

package cl.ucn.disc.arqsist.library.dao;

import cl.ucn.disc.arqsist.library.model.Book;
import com.j256.ormlite.support.ConnectionSource;

import java.sql.SQLException;
import java.util.List;

/**
 * Data access object for {@link Book} entities.
 * All CRUD operations and the transaction helper are inherited from {@link BaseDao}.
 */
public final class BookDao extends BaseDao<Book> {

    /**
     * Creates the DAO for {@link Book}.
     *
     * @param connectionSource the connection source used to create the underlying ORMLite DAO.
     */
    public BookDao(ConnectionSource connectionSource) {
        super(connectionSource, Book.class);
    }

    /**
     * Reads one page of books, ordered by id ascending.
     *
     * @param offset the number of books to skip.
     * @param limit  the maximum number of books to return.
     * @return the books of the page. The list is empty if the offset is past the last book.
     * @throws RuntimeException if the query fails.
     */
    public List<Book> listPage(long offset, int limit) {
        try {
            return dao.queryBuilder()
                    .orderBy("id", true)
                    .limit((long) limit)
                    .offset(offset)
                    .query();
        } catch (SQLException e) {
            throw new RuntimeException("Error listing books", e);
        }
    }

    /**
     * Counts every book of the table.
     *
     * @return the total number of books.
     * @throws RuntimeException if the query fails.
     */
    public long count() {
        try {
            return dao.countOf();
        } catch (SQLException e) {
            throw new RuntimeException("Error counting books", e);
        }
    }
}
