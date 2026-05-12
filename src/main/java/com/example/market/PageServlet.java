package com.example.market;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

@WebServlet({"/publish", "/profile", "/login", "/register"})
public class PageServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
        String path = request.getServletPath();
        if ("/publish".equals(path) || "/profile".equals(path)) {
            if (!UserSession.isLoggedIn(request)) {
                String target = "/publish".equals(path) ? "publish" : "profile";
                response.sendRedirect(request.getContextPath() + "/login.html?redirect=" + target);
                return;
            }
            request.getRequestDispatcher(path + ".html").forward(request, response);
            return;
        }
        if ("/login".equals(path)) {
            request.getRequestDispatcher("/login.html").forward(request, response);
            return;
        }
        if ("/register".equals(path)) {
            request.getRequestDispatcher("/register.html").forward(request, response);
        }
    }
}
