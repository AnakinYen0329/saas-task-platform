package com.yensf.saas.config;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.*;
import org.springframework.web.filter.OncePerRequestFilter;
import javax.crypto.SecretKey;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Configuration
public class SecurityConfig {
  @Value("${app.jwt-secret:}") String secret;
  @Value("${app.cors-origins}") String corsOrigins;

  @Bean PasswordEncoder passwordEncoder(){return new BCryptPasswordEncoder();}
  @Bean SecretKey jwtKey(){
    if(secret==null||secret.getBytes(StandardCharsets.UTF_8).length<32)
      throw new IllegalStateException("JWT_SECRET must be at least 32 bytes");
    return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
  }
  @Bean SecurityFilterChain chain(HttpSecurity http, SecretKey key) throws Exception {
    http.csrf(c->c.disable())
      .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .cors(c->c.configurationSource(req->{
        CorsConfiguration cfg=new CorsConfiguration();
        cfg.setAllowedOrigins(Arrays.stream(corsOrigins.split(",")).map(String::trim).toList());
        cfg.setAllowedMethods(List.of("GET","POST","PUT","PATCH","DELETE","OPTIONS"));
        cfg.setAllowedHeaders(List.of("*")); cfg.setAllowCredentials(true); return cfg;
      }))
      .authorizeHttpRequests(a->a
        .requestMatchers("/api/auth/**","/actuator/health","/swagger-ui/**","/swagger-ui.html","/v3/api-docs/**").permitAll()
        .anyRequest().authenticated())
      .exceptionHandling(e->e.authenticationEntryPoint((req,res,ex)->{
        res.setStatus(401); res.setContentType("application/json");
        res.getWriter().write("{\"status\":401,\"code\":\"UNAUTHORIZED\",\"message\":\"請先登入\"}");
      }))
      .addFilterBefore(new JwtFilter(key), UsernamePasswordAuthenticationFilter.class);
    return http.build();
  }
  static class JwtFilter extends OncePerRequestFilter{
    final SecretKey key; JwtFilter(SecretKey k){key=k;}
    protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain) throws ServletException,IOException{
      String h=req.getHeader("Authorization");
      if(h!=null&&h.startsWith("Bearer ")){
        try{
          Claims c=Jwts.parser().verifyWith(key).build().parseSignedClaims(h.substring(7)).getPayload();
          Long uid=Long.valueOf(c.getSubject());
          var auth=new UsernamePasswordAuthenticationToken(uid,null,List.of(new SimpleGrantedAuthority("ROLE_USER")));
          SecurityContextHolder.getContext().setAuthentication(auth);
        }catch(Exception ignored){}
      }
      chain.doFilter(req,res);
    }
  }
}
