package it.bestphilosophers.content;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Modifica e ripristino dei contenuti: solo per l'amministratore. */
@RestController
@RequestMapping("/api/admin/edits")
@ResponseStatus(HttpStatus.NO_CONTENT)
public class EditController {

    private final EditService edits;

    public EditController(EditService edits) {
        this.edits = edits;
    }

    @PutMapping("/philosophers/{slug}")
    public void card(@PathVariable String slug, @RequestBody Card card) {
        edits.saveCard(slug, card);
    }

    @DeleteMapping("/philosophers/{slug}")
    public void restoreCard(@PathVariable String slug) {
        edits.restore("FILOSOFO", slug);
    }

    @PutMapping("/fallacies/{slug}")
    public void fallacy(@PathVariable String slug, @RequestBody Fallacy fallacy) {
        edits.saveFallacy(slug, fallacy);
    }

    @DeleteMapping("/fallacies/{slug}")
    public void restoreFallacy(@PathVariable String slug) {
        edits.restore("FALLACIA", slug);
    }
}
