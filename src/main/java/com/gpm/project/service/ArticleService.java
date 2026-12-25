package com.gpm.project.service;

import com.gpm.project.domain.Affaire;
import com.gpm.project.domain.AffaireArticle;
import com.gpm.project.domain.AffaireSocieteAdj;
import com.gpm.project.domain.Article;
import com.gpm.project.repository.AffaireArticleRepository;
import com.gpm.project.repository.AffaireRepository;
import com.gpm.project.repository.AffaireSocieteAdjRepository;
import com.gpm.project.repository.ArticleRepository;
import com.gpm.project.security.AuthoritiesConstants;
import com.gpm.project.security.SecurityUtils;
import com.gpm.project.service.dto.AffaireArticleDTO;
import com.gpm.project.service.dto.ArticleDTO;
import com.gpm.project.service.dto.ArticleImportResultDTO;
import com.gpm.project.service.mapper.ArticleMapper;
import com.gpm.project.web.rest.errors.BadRequestAlertException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Service Implementation for managing {@link Article}.
 */
@Service
@Transactional
public class ArticleService {

    private final Logger log = LoggerFactory.getLogger(ArticleService.class);

    private final ArticleRepository articleRepository;

    private final ArticleMapper articleMapper;

    private final AffaireArticleRepository affaireArticleRepository;

    private final AffaireRepository affaireRepository;

    public ArticleService(
        ArticleRepository articleRepository,
        ArticleMapper articleMapper,
        AffaireArticleRepository affaireArticleRepository,
        AffaireRepository affaireRepository
    ) {
        this.articleRepository = articleRepository;
        this.articleMapper = articleMapper;
        this.affaireArticleRepository = affaireArticleRepository;
        this.affaireRepository = affaireRepository;
    }

    /**
     * Save a article.
     *
     * @param articleDTO the entity to save.
     * @return the persisted entity.
     */
    public ArticleDTO save(ArticleDTO articleDTO) {
        log.debug("Request to save Article : {}", articleDTO);
        Article article = articleMapper.toEntity(articleDTO);
        article = articleRepository.save(article);
        return articleMapper.toDto(article);
    }

    /**
     * Update a article.
     *
     * @param articleDTO the entity to save.
     * @return the persisted entity.
     */
    public ArticleDTO update(ArticleDTO articleDTO) {
        log.debug("Request to update Article : {}", articleDTO);
        assertCodeUniqueInLinkedAffaires(articleDTO.getId(), articleDTO.getCode());
        Article article = articleMapper.toEntity(articleDTO);
        article = articleRepository.save(article);
        return articleMapper.toDto(article);
    }

    /**
     * Partially update a article.
     *
     * @param articleDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Optional<ArticleDTO> partialUpdate(ArticleDTO articleDTO) {
        log.debug("Request to partially update Article : {}", articleDTO);

        return articleRepository
            .findById(articleDTO.getId())
            .map(existingArticle -> {
                articleMapper.partialUpdate(existingArticle, articleDTO);
                assertCodeUniqueInLinkedAffaires(existingArticle.getId(), existingArticle.getCode());

                return existingArticle;
            })
            .map(articleRepository::save)
            .map(articleMapper::toDto);
    }

    private void assertCodeUniqueInLinkedAffaires(Long articleId, String code) {
        if (articleId != null && code != null && affaireArticleRepository.existsCodeConflictForArticle(articleId, code)) {
            throw new BadRequestAlertException(
                "Ce code existe déjà sur un autre article d'une affaire liée",
                "projectServiceArticle",
                "codeexists"
            );
        }
    }

    /**
     * Get all the articles.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Page<ArticleDTO> findAll(Pageable pageable) {
        log.debug("Request to get all Articles");
        //        List<Article> articles = articleRepository.findAll();
        //        log.debug("Request to get all Articles  : {}", articles);
        Page<ArticleDTO> page = articleRepository.findAll(pageable).map(articleMapper::toDto);
        //        log.debug("Request to get all Articles  Pageable: {}", articles.stream().toList());

        //        maskPriceIfNotAllowed(page.getContent());
        return page;
    }

    /**
     * Get one article by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Optional<ArticleDTO> findOne(Long id) {
        log.debug("Request to get Article : {}", id);
        Optional<ArticleDTO> result = articleRepository.findById(id).map(articleMapper::toDto);
        //        result.ifPresent(dto -> maskPriceIfNotAllowed(List.of(dto)));
        return result;
    }

    @Transactional(readOnly = true)
    public List<ArticleDTO> findAllByIds(List<Long> ids) {
        log.debug("Request to get Articles by ids : {}", ids);
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return articleRepository.findAllById(ids).stream().map(articleMapper::toDto).collect(Collectors.toList());
    }

    /**
     * Delete the article by id.
     *
     * @param id the id of the entity.
     */
    public void delete(Long id) {
        log.debug("Request to delete Article : {}", id);
        articleRepository.deleteById(id);
    }

    public ArticleImportResultDTO importArticles(MultipartFile file, Long affaireId) throws IOException {
        log.debug("Request to import Articles");

        List<String> errors = new ArrayList<>();
        int successCount = 0;
        DataFormatter formatter = new DataFormatter();

        Affaire affaire = affaireRepository.findById(affaireId).orElseThrow(() -> new RuntimeException("Affaire not found"));

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);

            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);

                if (row == null) {
                    continue;
                }

                int excelLine = i + 1;

                try {
                    String designation = getCellString(row, 0, formatter);
                    String code = getCellString(row, 1, formatter);
                    String uniteMesure = getCellString(row, 2, formatter);
                    String codeClient = getCellString(row, 3, formatter);
                    BigDecimal prixUnitHT = getCellBigDecimal(row, 4, formatter);
                    String granularite = getCellString(row, 5, formatter);
                    BigDecimal prixAchat = getCellBigDecimal(row, 6, formatter);
                    String itemCode = getCellString(row, 7, formatter);
                    String familleArticle = getCellString(row, 8, formatter);
                    String codeGroupe = getCellString(row, 9, formatter);

                    // Required fields
                    if (isBlank(designation) || isBlank(code) || isBlank(uniteMesure)) {
                        errors.add("Ligne " + excelLine + " : champs obligatoires manquants (Label, Code Africom services, UNIT)");
                        continue;
                    }

                    // Duplicate code dans la même affaire (même code autorisé dans une autre affaire)
                    if (affaireArticleRepository.existsByAffaireIdAndArticleCode(affaireId, code.trim())) {
                        errors.add("Ligne " + excelLine + " : le code '" + code.trim() + "' existe déjà dans cette affaire");
                        continue;
                    }

                    Article article = new Article();
                    article.setDesignation(designation.trim());
                    article.setCode(code.trim());
                    article.setUniteMesure(uniteMesure.trim());
                    article.setCodeClient(codeClient);
                    article.setPrixUnitHT(prixUnitHT);
                    article.setGranularite(granularite);
                    article.setPrixAchat(prixAchat);
                    article.setItemCode(itemCode);
                    article.setFamilleArticle(familleArticle);
                    article.setCodeGroupe(codeGroupe);

                    article.setCreatedAt(ZonedDateTime.now());

                    articleRepository.save(article);
                    successCount++;

                    AffaireArticle affaireArticle = new AffaireArticle().affaire(affaire).article(article);

                    affaireArticleRepository.save(affaireArticle);
                } catch (Exception e) {
                    log.error("Erreur lors de l'import de la ligne {}", excelLine, e);
                    errors.add("Ligne " + excelLine + " : erreur inattendue - " + e.getMessage());
                }
            }
        }

        ArticleImportResultDTO result = new ArticleImportResultDTO();
        result.setSuccessCount(successCount);
        result.setErrors(errors);

        return result;
    }

    public byte[] generateArticleImportTemplate() throws IOException {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Articles");

            String[] headers = {
                "Label",
                "Code Africom services",
                "UNIT",
                "CODE CLIENT",
                "UNIT PRICE",
                "Granularite",
                "Prix Achat",
                "ITEM CODE",
                "FAMILLE ARTICLE",
                "Code Groupé",
            };

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();

            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());

            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);

            Row headerRow = sheet.createRow(0);

            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(i, 22 * 256);
            }

            workbook.write(out);
            return out.toByteArray();
        }
    }

    private BigDecimal getCellBigDecimal(Row row, int idx, DataFormatter formatter) {
        String value = getCellString(row, idx, formatter);

        if (value == null) {
            return null;
        }

        try {
            value = value.replace(" ", "").replace(",", ".");
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String getCellString(Row row, int idx, DataFormatter formatter) {
        Cell cell = row.getCell(idx);
        if (cell == null) {
            return null;
        }
        String value = formatter.formatCellValue(cell).trim();
        return value.isEmpty() ? null : value;
    }

    private Float getCellFloat(Row row, int idx, DataFormatter formatter) {
        String value = getCellString(row, idx, formatter);
        if (value == null) {
            return null;
        }
        try {
            return Float.parseFloat(value.replace(",", "."));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
    /**
     * Masque les champs de prix (prixUnitHT, prixAchat) pour les utilisateurs
     * qui n'ont pas l'autorité ROLE_CAN_SEE_PRICE.
     */
    //    private void maskPriceIfNotAllowed(List<ArticleDTO> dtos) {
    //        if (!SecurityUtils.hasCurrentUserThisAuthority(AuthoritiesConstants.CAN_SEE_PRICE)) {
    //            dtos.forEach(dto -> {
    //                dto.setPrixUnitHT(null);
    //                dto.setPrixAchat(null);
    //            });
    //        }
    //    }
}
