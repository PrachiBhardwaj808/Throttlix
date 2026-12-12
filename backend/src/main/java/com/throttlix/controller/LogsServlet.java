package com.throttlix.controller;

import com.throttlix.service.RequestLogService;
import com.throttlix.service.RequestLogService.PagedLogsResult;
import com.throttlix.util.ManagementJsonSupport;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;

@WebServlet("/api/logs")
public class LogsServlet extends HttpServlet {

    private final RequestLogService logService;

    public LogsServlet() {
        this(new RequestLogService());
    }

    public LogsServlet(RequestLogService logService) {
        this.logService = logService;
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        String search = request.getParameter("search");
        String status = request.getParameter("status");
        String endpoint = request.getParameter("endpoint");
        String algorithm = request.getParameter("algorithm");
        int page = parseIntOrDefault(request.getParameter("page"), 1);
        int pageSize = parseIntOrDefault(request.getParameter("pageSize"), 10);

        try {
            PagedLogsResult result = logService.getLogs(search, status, endpoint, algorithm, page, pageSize);
            response.setStatus(HttpServletResponse.SC_OK);
            response.getWriter().write(ManagementJsonSupport.logsToJson(result));
        } catch (SQLException e) {
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            response.getWriter().write(ManagementJsonSupport.errorToJson("ERROR", 500, "Failed to retrieve request logs"));
        }
    }

    private static int parseIntOrDefault(String raw, int fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
