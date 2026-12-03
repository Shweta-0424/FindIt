package com.campustrace.model;

public class ImageData {
    private String url = "";
    private String publicId = "";

    public ImageData() {
    }

    public ImageData(String url, String publicId) {
        this.url = url != null ? url : "";
        this.publicId = publicId != null ? publicId : "";
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url != null ? url : "";
    }

    public String getPublicId() {
        return publicId;
    }

    public void setPublicId(String publicId) {
        this.publicId = publicId != null ? publicId : "";
    }
}
