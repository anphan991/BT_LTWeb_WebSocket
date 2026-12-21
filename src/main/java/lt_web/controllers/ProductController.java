package lt_web.controllers;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import lt_web.dto.ProductDTO;
import lt_web.entity.User;
import lt_web.exceptions.DataAccessException;
import lt_web.security.SecurityUtils;
import lt_web.services.CategoryService;
import lt_web.services.ProductService;
import lt_web.services.UserService;
import lt_web.utils.AdminAccess;
import lt_web.utils.CloudinaryService;
import lt_web.utils.Constant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

@Controller
public class ProductController {
    private static final Logger LOGGER = LoggerFactory.getLogger(ProductController.class);
    public static final int PAGE_SIZE = 6;

    private final ProductService productService;
    private final CategoryService categoryService;
    private final UserService userService;
    private final CloudinaryService cloudinaryService;

    @Autowired
    public ProductController(
            ProductService productService,
            CategoryService categoryService,
            UserService userService,
            CloudinaryService cloudinaryService) {
        this.productService = productService;
        this.categoryService = categoryService;
        this.userService = userService;
        this.cloudinaryService = cloudinaryService;
    }

    @GetMapping({"/products", "/admin/product/list"})
    public String listProducts(
            @RequestParam(value = "keyword", required = false) String rawKeyword,
            @RequestParam(value = "categoryId", required = false) Integer categoryId,
            @RequestParam(value = "scope", required = false) String rawScope,
            @RequestParam(value = "uid", required = false) Integer uid,
            @RequestParam(value = "page", required = false, defaultValue = "1") Integer pageParam,
            HttpServletRequest req,
            Model model) {
        User current = SecurityUtils.resolveCurrentUser(req, userService);
        if (current == null) {
            return "redirect:/login?requireAuth=1";
        }

        String keyword = (rawKeyword != null && !rawKeyword.isBlank()) ? rawKeyword.trim() : null;
        String scope = (rawScope != null && !rawScope.isBlank()) ? rawScope.trim().toLowerCase() : "all";
        Integer filterUserId = null;
        if (uid != null && uid > 0) {
            filterUserId = uid;
            scope = "user";
        } else if ("mine".equals(scope)) {
            filterUserId = current.getId();
        }

        int requestedPage = Math.max(1, pageParam == null ? 1 : pageParam);
        Page<ProductDTO> result = productService.search(keyword, categoryId, filterUserId, requestedPage - 1, PAGE_SIZE);
        int totalPages = Math.max(1, result.getTotalPages());
        if (requestedPage > totalPages && totalPages > 0) {
            result = productService.search(keyword, categoryId, filterUserId, totalPages - 1, PAGE_SIZE);
            requestedPage = totalPages;
        }

        long totalProducts = productService.count();
        long myProductCount = productService.countByUserId(current.getId());

        model.addAttribute("productPage", result);
        model.addAttribute("productList", result.getContent());
        model.addAttribute("currentPage", requestedPage);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("filteredProducts", result.getTotalElements());
        model.addAttribute("totalProducts", totalProducts);
        model.addAttribute("myProductCount", myProductCount);
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedCategoryId", categoryId);
        model.addAttribute("scope", scope);
        model.addAttribute("selectedUserId", filterUserId);
        model.addAttribute("categories", categoryService.getAll());
        return Constant.View.PRODUCT_LIST;
    }

    @GetMapping({"/products/add", "/products/create", "/admin/product/add"})
    public String showAddForm(HttpServletRequest req, Model model) {
        if (SecurityUtils.resolveCurrentUser(req, userService) == null) {
            return "redirect:/login?requireAuth=1";
        }
        ProductDTO dto = ProductDTO.builder()
                .price(BigDecimal.ZERO)
                .quantity(1)
                .status(1)
                .build();
        return prepareForm(model, dto, "add", null);
    }

    @PostMapping({"/products/add", "/products/create", "/admin/product/add"})
    public String handleAdd(
            @Valid @ModelAttribute("product") ProductDTO product,
            BindingResult bindingResult,
            @RequestParam(value = "imageFile", required = false) MultipartFile imageFile,
            @RequestParam(value = "image", required = false) MultipartFile image,
            HttpServletRequest req,
            Model model) {
        User current = SecurityUtils.resolveCurrentUser(req, userService);
        if (current == null) {
            return "redirect:/login?requireAuth=1";
        }
        if (product.getQuantity() == null) {
            product.setQuantity(1);
        }
        if (bindingResult.hasErrors()) {
            return prepareForm(model, product, "add", "Vui lòng kiểm tra lại thông tin sản phẩm.");
        }
        MultipartFile effectiveImage = resolveUploadedImage(imageFile, image, product.getImage());
        try {
            productService.create(product, effectiveImage, current);
            return "redirect:/products?saved=1";
        } catch (IllegalStateException e) {
            bindingResult.rejectValue("images", "file.size", e.getMessage());
            return prepareForm(model, product, "add", e.getMessage());
        } catch (DataAccessException e) {
            LOGGER.warn("Không thể thêm sản phẩm", e);
            return prepareForm(model, product, "add", e.getMessage());
        }
    }

    @GetMapping("/products/{id}")
    public String viewDetail(@PathVariable("id") Long id, HttpServletRequest req, Model model) {
        User current = SecurityUtils.resolveCurrentUser(req, userService);
        ProductDTO dto = productService.findById(id);
        if (dto == null) {
            return current == null ? "redirect:/" : "redirect:/products?productError=missing";
        }
        model.addAttribute("product", dto);
        return Constant.View.PRODUCT_DETAIL;
    }

    @GetMapping({"/products/edit/{id}", "/products/edit"})
    public String showEditForm(
            @PathVariable(value = "id", required = false) Long pathId,
            @RequestParam(value = "id", required = false) Long queryId,
            HttpServletRequest req,
            Model model) {
        User current = SecurityUtils.resolveCurrentUser(req, userService);
        if (current == null) {
            return "redirect:/login?requireAuth=1";
        }
        Long id = pathId != null ? pathId : queryId;
        ProductDTO dto = productService.findById(id);
        if (dto == null) {
            return "redirect:/products?productError=missing";
        }
        if (!canManage(dto, current, AdminAccess.isAdmin(req))) {
            return "redirect:/products?productError=forbidden";
        }
        return prepareForm(model, dto, "edit", null);
    }

    @PostMapping({"/products/edit/{id}", "/products/edit"})
    public String handleEdit(
            @PathVariable(value = "id", required = false) Long pathId,
            @RequestParam(value = "id", required = false) Long queryId,
            @Valid @ModelAttribute("product") ProductDTO product,
            BindingResult bindingResult,
            @RequestParam(value = "imageFile", required = false) MultipartFile imageFile,
            @RequestParam(value = "image", required = false) MultipartFile image,
            HttpServletRequest req,
            Model model) {
        User current = SecurityUtils.resolveCurrentUser(req, userService);
        if (current == null) {
            return "redirect:/login?requireAuth=1";
        }
        Long id = pathId != null ? pathId : (queryId != null ? queryId : product.getId());
        ProductDTO existing = productService.findById(id);
        if (existing == null) {
            return "redirect:/products?productError=missing";
        }
        if (!canManage(existing, current, AdminAccess.isAdmin(req))) {
            return "redirect:/products?productError=forbidden";
        }
        product.setId(id);
        if (product.getQuantity() == null) {
            product.setQuantity(existing.getQuantity() != null ? existing.getQuantity() : 1);
        }
        if (product.getImages() == null || product.getImages().isBlank()) {
            product.setImages(existing.getImages());
        }
        if (bindingResult.hasErrors()) {
            return prepareForm(model, product, "edit", "Vui lòng kiểm tra lại thông tin cập nhật.");
        }
        MultipartFile effectiveImage = resolveUploadedImage(imageFile, image, product.getImage());
        try {
            productService.update(id, product, effectiveImage, current, AdminAccess.isAdmin(req));
            return "redirect:/products?updated=1";
        } catch (IllegalStateException e) {
            bindingResult.rejectValue("images", "file.size", e.getMessage());
            return prepareForm(model, product, "edit", e.getMessage());
        } catch (SecurityException e) {
            return "redirect:/products?productError=forbidden";
        } catch (DataAccessException e) {
            LOGGER.warn("Không thể cập nhật sản phẩm", e);
            return prepareForm(model, product, "edit", e.getMessage());
        }
    }

    @GetMapping("/products/delete/{id}")
    public String confirmDelete(@PathVariable("id") Long id, HttpServletRequest req, Model model) {
        User current = SecurityUtils.resolveCurrentUser(req, userService);
        if (current == null) {
            return "redirect:/login?requireAuth=1";
        }
        ProductDTO dto = productService.findById(id);
        if (dto == null) {
            return "redirect:/products?productError=missing";
        }
        if (!canManage(dto, current, AdminAccess.isAdmin(req))) {
            return "redirect:/products?productError=forbidden";
        }
        model.addAttribute("product", dto);
        return Constant.View.PRODUCT_DELETE;
    }

    @PostMapping({"/products/delete/{id}", "/products/delete"})
    public String handleDelete(
            @PathVariable(value = "id", required = false) Long pathId,
            @RequestParam(value = "id", required = false) Long queryId,
            HttpServletRequest req) {
        User current = SecurityUtils.resolveCurrentUser(req, userService);
        if (current == null) {
            return "redirect:/login?requireAuth=1";
        }
        Long id = pathId != null ? pathId : queryId;
        try {
            boolean deleted = productService.delete(id, current, AdminAccess.isAdmin(req));
            return deleted ? "redirect:/products?deleted=1" : "redirect:/products?productError=missing";
        } catch (SecurityException e) {
            return "redirect:/products?productError=forbidden";
        }
    }

    private String prepareForm(Model model, ProductDTO dto, String mode, String alert) {
        model.addAttribute("product", dto);
        model.addAttribute("formMode", mode);
        model.addAttribute("categories", categoryService.getAll());
        model.addAttribute("cloudinaryConfigured", cloudinaryService != null && cloudinaryService.isConfigured());
        if (alert != null && !alert.isBlank()) {
            model.addAttribute("alert", alert);
        }
        return Constant.View.PRODUCT_FORM;
    }

    private boolean canManage(ProductDTO dto, User actor, boolean isAdmin) {
        if (isAdmin || actor.getRoleid() == 1 || actor.getRoleid() == 2) {
            return true;
        }
        return dto.getUserId() != null && dto.getUserId() == actor.getId();
    }

    private MultipartFile resolveUploadedImage(MultipartFile imageFile, MultipartFile image, MultipartFile dtoImage) {
        if (imageFile != null && !imageFile.isEmpty()) {
            return imageFile;
        }
        if (image != null && !image.isEmpty()) {
            return image;
        }
        return (dtoImage != null && !dtoImage.isEmpty()) ? dtoImage : null;
    }
}
