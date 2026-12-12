package com.throttlix.controller;

import com.throttlix.dao.RequestLogDAO.DashboardAnalytics;
import com.throttlix.service.RequestLogService;
import com.throttlix.util.ManagementJsonSupport;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;

@WebServlet("/api/analytics")
public class AnalyticsServlet extends HttpServlet {

    private final RequestLogService logService;

    public AnalyticsServlet() {
        this(new RequestLogService());
    }

    public AnalyticsServlet(RequestLogService logService) {
        this.logService = logService;
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        try {
            DashboardAnalytics analytics = logService.getDashboardAnalytics();
            response.setStatus(HttpServletResponse.SC_OK);
            response.getWriter().write(ManagementJsonSupport.analyticsToJson(analytics));
        } catch (SQLException e) {
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            response.getWriter().write(ManagementJsonSupport.errorToJson("ERROR", 500, "Failed to retrieve analytics"));
        }
    }
}
