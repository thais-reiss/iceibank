package com.iceibank.agencia_java.security;

import com.iceibank.agencia_java.config.AgenciaConfig;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
public class AutenticacaoInternaFilter extends OncePerRequestFilter {

    public static final String CABECALHO = "x-token-interno";

    private final AgenciaConfig agenciaConfig;

    public AutenticacaoInternaFilter(AgenciaConfig agenciaConfig) {
        this.agenciaConfig = agenciaConfig;
    }

    public static boolean rotaInterna(HttpServletRequest request) {
        String caminho = request.getRequestURI();
        String metodo = request.getMethod();
        return caminho.startsWith("/2pc/")
                || (metodo.equals("POST") && (caminho.equals("/bully/eleicao") || caminho.equals("/bully/coordenador")));
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return !rotaInterna(request);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String recebido = request.getHeader(CABECALHO);
        byte[] esperado = agenciaConfig.getTokenInterno().getBytes(StandardCharsets.UTF_8);

        if (recebido == null || !MessageDigest.isEqual(recebido.getBytes(StandardCharsets.UTF_8), esperado)) {
            response.setStatus(401);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"erro\":\"Token interno ausente ou inválido.\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }
}
