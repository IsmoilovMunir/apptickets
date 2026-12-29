package com.surnekev.ticketing.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Вложения заявок лежат в uploads/scheme-requests и выдаются только через
 * защищённый API. Прямой адрес каталога закрыт.
 */
@RestController
public class PrivateUploadBlockController {

    @RequestMapping({"/uploads/scheme-requests", "/uploads/scheme-requests/**"})
    public ResponseEntity<Void> block() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
    }

    @GetMapping("/uploads/scheme-requests/")
    public ResponseEntity<Void> blockDirectory() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
    }
}
