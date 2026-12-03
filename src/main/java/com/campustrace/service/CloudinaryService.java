package com.campustrace.service;

import com.campustrace.exception.ApiException;
import com.campustrace.model.ImageData;
import com.cloudinary.Cloudinary;
import com.cloudinary.Transformation;
import com.cloudinary.utils.ObjectUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

@Service
public class CloudinaryService {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    private final Cloudinary cloudinary;

    public CloudinaryService(Cloudinary cloudinary) {
        this.cloudinary = cloudinary;
    }

    public ImageData uploadImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return new ImageData();
        }

        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only image files are allowed");
        }

        String originalName = file.getOriginalFilename();
        if (originalName != null && originalName.contains(".")) {
            String ext = originalName.substring(originalName.lastIndexOf('.') + 1).toLowerCase();
            if (!ALLOWED_EXTENSIONS.contains(ext)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Only jpg, jpeg, png, and webp images are allowed");
            }
        }

        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> result = cloudinary.uploader().upload(
                    file.getBytes(),
                    ObjectUtils.asMap(
                            "folder", "campustrace/items",
                            "transformation", new Transformation()
                                    .width(800)
                                    .height(800)
                                    .crop("limit")
                                    .quality("auto")
                    )
            );
            String url = String.valueOf(result.getOrDefault("secure_url", result.getOrDefault("url", "")));
            String publicId = String.valueOf(result.getOrDefault("public_id", ""));
            return new ImageData(url, publicId);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to upload image");
        }
    }

    public void deleteImage(String publicId) {
        if (publicId == null || publicId.isBlank()) {
            return;
        }
        try {
            cloudinary.uploader().destroy(publicId, ObjectUtils.emptyMap());
        } catch (Exception ignored) {
            // Avoid failing item update/delete if remote cleanup fails
        }
    }
}