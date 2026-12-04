/*
 * Copyright (c) 2026. Arquitectura de Sistemas, DISC, UCN, Antofagasta.
 */

package cl.ucn.disc.arqsist.library.controller;

import cl.ucn.disc.arqsist.library.model.Book;
import cl.ucn.disc.arqsist.library.service.BookService;
import io.javalin.config.JavalinConfig;
import io.javalin.http.Context;

/**
 * HTTP routes for the book catalog.
 */
public final class BookController {

    /**
     * The catalog service.
     */
    private final BookService service;

    /**
     * Creates the controller.
     *
     * @param service the catalog service.
     */
    public BookController(BookService service) {
        this.service = service;
    }

    /**
     * Registers the book routes: {@code GET /books?page=1&size=20}, {@code GET /books/{id}} and
     * {@code POST /books}. The list route returns one page of books.
     *
     * @param config the Javalin configuration that receives the routes.
     */
    public void register(JavalinConfig config) {
        config.routes.get("/books", ctx -> {
            int page = intParam(ctx, "page", 1);
            int size = intParam(ctx, "size", 20);
            ctx.json(service.listPage(page, size));
        });
        config.routes.get("/books/{id}", ctx -> ctx.json(service.findById(Integer.parseInt(ctx.pathParam("id")))));
        config.routes.post("/books", ctx -> ctx.json(service.create(ctx.bodyAsClass(Book.class))));
    }

    /**
     * Reads an integer query parameter.
     *
     * @param ctx          the request context.
     * @param name         the name of the query parameter.
     * @param defaultValue the value to use when the parameter is absent.
     * @return the value of the parameter, or the default value.
     * @throws NumberFormatException if the parameter is present and is not a number.
     */
    private static int intParam(Context ctx, String name, int defaultValue) {
        String value = ctx.queryParam(name);
        return value == null ? defaultValue : Integer.parseInt(value);
    }
}
