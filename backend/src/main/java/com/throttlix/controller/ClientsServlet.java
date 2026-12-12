package com.throttlix.controller;

import com.throttlix.service.ApiKeyManagementService;
import com.throttlix.util.ManagementJsonSupport;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;

@WebServlet("/api/clients")
public class ClientsServlet extends HttpServlet {

    private final ApiKeyManagementService managementService;

    public ClientsServlet() {
        this(new ApiKeyManagementService());
    }

    public ClientsServlet(ApiKeyManagementService managementService) {
        this.managementService = managementService;
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        try {
            String json = ManagementJsonSupport.clientsToJson(managementService.listClients());
            response.setStatus(HttpServletResponse.SC_OK);
            response.getWriter().write(json);
        } catch (SQLException e) {
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            response.getWriter().write(ManagementJsonSupport.errorToJson(
                    "ERROR", 500, "Failed to retrieve clients from database"));
        }
    }
}
