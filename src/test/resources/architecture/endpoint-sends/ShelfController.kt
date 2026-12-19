package com.lumeserve.api.shelf

import com.lumeserve.api.platform.web.Sends
import io.swagger.v3.oas.annotations.Hidden
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RestController

@RestController
class ShelfController {
    @PostMapping("/shelves")
    @Sends(AddShelf.Command::class)
    fun add() = Unit

    @GetMapping("/shelves")
    fun list() = Unit

    @Hidden
    @GetMapping("/shelves/hidden")
    fun hidden() = Unit
}

@Hidden
@RestController
class ShelfMetadataController {
    @GetMapping("/.well-known/shelf")
    fun metadata() = Unit
}
