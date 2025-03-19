package com.zuehlke.securesoftwaredevelopment.controller;

import com.zuehlke.securesoftwaredevelopment.config.AuditLogger;
import com.zuehlke.securesoftwaredevelopment.domain.*;
import com.zuehlke.securesoftwaredevelopment.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Controller
public class BooksController {

    private static final Logger LOG = LoggerFactory.getLogger(BooksController.class);
    private static final AuditLogger auditLogger = AuditLogger.getAuditLogger(BooksController.class);

    private BookRepository bookRepository;
    private CommentRepository commentRepository;
    private RatingRepository ratingRepository;
    private PersonRepository userRepository;
    private VoucherRepository voucherRepository;
    private TagRepository tagRepository;

    public BooksController(BookRepository bookRepository, CommentRepository commentRepository, RatingRepository ratingRepository, PersonRepository userRepository, TagRepository tagRepository, VoucherRepository voucherRepository) {
        this.bookRepository = bookRepository;
        this.commentRepository = commentRepository;
        this.ratingRepository = ratingRepository;
        this.userRepository = userRepository;
        this.tagRepository = tagRepository;
        this.voucherRepository = voucherRepository;
    }

    @GetMapping("/")
    public String showSearch(Model model) {
        model.addAttribute("books", bookRepository.getAll());
        auditLogger.audit("Prikaz svih knjiga na početnoj stranici");
        LOG.info("Prikaz svih knjiga na početnoj stranici");
        return "books";
    }

    @GetMapping("/create-form")
    public String CreateForm(Model model) {
        model.addAttribute("tags", tagRepository.getAll());
        auditLogger.audit("Prikazana forma za kreiranje nove knjige");
        LOG.info("Prikazana forma za kreiranje nove knjige");
        return "create-form";
    }

    @GetMapping(value = "/api/books/search", produces = "application/json")
    @ResponseBody
    public List<Book> search(@RequestParam("query") String query) throws SQLException {
        List<Book> result = bookRepository.search(query);
        auditLogger.audit("Pretraga knjiga sa upitom: " + query);
        LOG.info("Pretraživanje knjiga za upit: {}", query);
        return result;
    }

    @GetMapping("/books")
    public String showBook(@RequestParam(name = "id", required = false) String id, Model model, Authentication authentication) {
        if (id == null) {
            model.addAttribute("books", bookRepository.getAll());
            auditLogger.audit("Prikaz svih knjiga na stranici 'books'");
            LOG.info("Prikaz svih knjiga na stranici 'books'");
            return "books";
        }

        User user = (User) authentication.getPrincipal();
        List<Tag> tagList = this.tagRepository.getAll();
        model.addAttribute("book", bookRepository.get(Integer.parseInt(id), tagList));
        List<Comment> comments = commentRepository.getAll(id);
        List<Rating> ratings = ratingRepository.getAll(id);
        Optional<Rating> userRating = ratings.stream().filter(rating -> rating.getUserId() == user.getId()).findFirst();

        if (userRating.isPresent()) {
            model.addAttribute("userRating", userRating.get().getRating());
        }

        if (ratings.size() > 0) {
            Integer sumRating = ratings.stream().map(rating -> rating.getRating()).reduce(0, (total, rating) -> total + rating);
            Double avgRating = (double) sumRating / ratings.size();
            model.addAttribute("averageRating", avgRating);
        }

        List<ViewComment> commentList = new ArrayList<>();
        for (Comment comment : comments) {
            Person person = userRepository.get("" + comment.getUserId());
            commentList.add(new ViewComment(person.getFirstName() + " " + person.getLastName(), comment.getComment()));
        }

        model.addAttribute("comments", commentList);

        auditLogger.audit("Prikazana knjiga sa ID: " + id);
        LOG.info("Prikazana knjiga sa ID: {}", id);

        return "book";
    }

    @PostMapping("/books")
    public String createBook(NewBook newBook) throws SQLException {
        List<Tag> tagList = this.tagRepository.getAll();
        List<Tag> tagsToInsert = newBook.getTags().stream().map(tagId -> tagList.stream().filter(tag -> tag.getId() == tagId).findFirst().get()).collect(Collectors.toList());
        Long id = bookRepository.create(newBook, tagsToInsert);

        LOG.info("Nova knjiga dodana sa ID: {}", id);

        return "redirect:/books?id=" + id;
    }

    @GetMapping("/buy-book/{id}")
    public String showBuyBook(
            @PathVariable("id") int id,
            @RequestParam(required = false) boolean addressError,
            @RequestParam(required = false) boolean bought,
            @RequestParam(required = false) boolean voucherUsed,
            Model model) {

        model.addAttribute("id", id);
        model.addAttribute("voucherUsed", voucherUsed);

        if (addressError) {
            model.addAttribute("addressError", true);
        } else if (bought) {
            model.addAttribute("bought", true);
        }

        auditLogger.audit("Prikazana stranica za kupovinu knjige sa ID: " + id);
        LOG.info("Prikazana stranica za kupovinu knjige sa ID: {}", id);

        return "buy-book";
    }

    @PostMapping("/buy-book/{id}")
    public String buyBook(@PathVariable("id") int id, String address, String voucher) {
        String voucherUsed = "";
        boolean exist = voucherRepository.checkIfVoucherExist(voucher);

        if (address.length() < 10) {
            return String.format("redirect:/buy-book/%s?addressError=true", id);
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()) {
            User user = (User) authentication.getPrincipal();

            if (exist) {
                if (voucherRepository.checkIfVoucherIsAssignedToUser(voucher, user.getId())) {
                    voucherRepository.deleteVoucher(voucher);
                    voucherUsed = "&voucherUsed=true";
                }
            }
        }

        auditLogger.audit("Knjiga sa ID: " + id + " kupljena sa voucherom: " + voucher);
        LOG.info("Knjiga sa ID: {} kupljena, voucher korišten: {}", id, voucherUsed);

        return String.format("redirect:/buy-book/%s?bought=true%s", id, voucherUsed);
    }
}
