/*
 * Copyright (c) 2026. Arquitectura de Sistemas, DISC, UCN, Antofagasta.
 */

package cl.ucn.disc.arqsist.library;

import cl.ucn.disc.arqsist.library.dao.BookDao;
import cl.ucn.disc.arqsist.library.db.Database;
import cl.ucn.disc.arqsist.library.model.Book;
import cl.ucn.disc.arqsist.library.service.BookService;
import cl.ucn.disc.arqsist.library.service.Page;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests the pagination of the book catalog: service and DAO. The database holds 25 books,
 * with the IDs 1 to 25.
 */
final class BookPaginationTest {

    /**
     * The number of books in the database.
     */
    private static final int BOOKS = 25;

    /**
     * The service under test.
     */
    private BookService service;

    /**
     * Builds an in-memory database with 25 books.
     *
     * @throws Exception if the database cannot start.
     */
    @BeforeEach
    void setUp() throws Exception {
        // The in-memory database keeps every test isolated.
        Database db = new Database("jdbc:sqlite::memory:");
        service = new BookService(new BookDao(db.connectionSource()));
        for (int i = 1; i <= BOOKS; i++) {
            service.create(new Book("Book " + i, "Author " + i, String.format("%013d", i), 1));
        }
    }

    /**
     * The first page holds only the requested number of books and reports the true total.
     */
    @Test
    void firstPageHasTheRequestedSizeAndTheTotal() {
        Page<Book> page = service.listPage(1, 10);

        assertEquals(10, page.items().size());
        assertEquals(1, page.page());
        assertEquals(10, page.size());
        assertEquals(BOOKS, page.total());
    }

    /**
     * The books are ordered by ID, and each page continues where the previous one ended.
     */
    @Test
    void pagesAreOrderedById() {
        assertEquals(range(1, 10), ids(service.listPage(1, 10)));
        assertEquals(range(11, 20), ids(service.listPage(2, 10)));
    }

    /**
     * The last page holds the remaining books.
     */
    @Test
    void lastPageHoldsTheRemainingBooks() {
        Page<Book> page = service.listPage(3, 10);

        assertEquals(range(21, 25), ids(page));
        assertEquals(BOOKS, page.total());
    }

    /**
     * A page after the last page is empty and still reports the true total.
     */
    @Test
    void pageAfterTheLastPageIsEmpty() {
        Page<Book> page = service.listPage(4, 10);

        assertTrue(page.items().isEmpty());
        assertEquals(BOOKS, page.total());
    }

    /**
     * The three bad inputs are rejected: page 0, size 0 and size 101.
     */
    @Test
    void badInputsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.listPage(0, 10));
        assertThrows(IllegalArgumentException.class, () -> service.listPage(1, 0));
        assertThrows(IllegalArgumentException.class, () -> service.listPage(1, 101));
    }

    /**
     * Extracts the IDs of the books of a page, in the same order.
     *
     * @param page the page.
     * @return the IDs of the books.
     */
    private static List<Integer> ids(Page<Book> page) {
        return page.items().stream().map(Book::getId).toList();
    }

    /**
     * Builds the list of consecutive numbers.
     *
     * @param first the first number.
     * @param last  the last number, included.
     * @return the numbers from first to last.
     */
    private static List<Integer> range(int first, int last) {
        return IntStream.rangeClosed(first, last).boxed().toList();
    }
}
