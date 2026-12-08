/*
 * Copyright (C) 2019-2026 Philip Helger
 * http://www.helger.com
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.en16931.cii2ubl.en2017;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import com.helger.base.state.ETriState;
import com.helger.base.string.StringHelper;
import com.helger.cii.d16b.CIID16BCrossIndustryInvoiceTypeMarshaller;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.diagnostics.error.list.IErrorList;
import com.helger.en16931.cii2ubl.AbstractCIIToUBLConverterBase;
import com.helger.jaxb.validation.WrappedCollectingValidationEventHandler;

import oasis.names.specification.ubl.schema.xsd.creditnote_21.CreditNoteType;
import oasis.names.specification.ubl.schema.xsd.invoice_21.InvoiceType;
import un.unece.uncefact.data.standard.crossindustryinvoice._100.CrossIndustryInvoiceType;
import un.unece.uncefact.data.standard.reusableaggregatebusinessinformationentity._100.ExchangedDocumentType;
import un.unece.uncefact.data.standard.reusableaggregatebusinessinformationentity._100.HeaderTradeSettlementType;
import un.unece.uncefact.data.standard.reusableaggregatebusinessinformationentity._100.SupplyChainTradeTransactionType;
import un.unece.uncefact.data.standard.reusableaggregatebusinessinformationentity._100.TradePartyType;
import un.unece.uncefact.data.standard.reusableaggregatebusinessinformationentity._100.TradeSettlementHeaderMonetarySummationType;
import un.unece.uncefact.data.standard.unqualifieddatatype._100.AmountType;
import un.unece.uncefact.data.standard.unqualifieddatatype._100.CodeType;
import un.unece.uncefact.data.standard.unqualifieddatatype._100.IDType;
import un.unece.uncefact.data.standard.unqualifieddatatype._100.IndicatorType;
import un.unece.uncefact.data.standard.unqualifieddatatype._100.QuantityType;
import un.unece.uncefact.data.standard.unqualifieddatatype._100.TextType;

/**
 * Base class for the conversion from CII D16B to UBL according to the EN 16931:2017 syntax binding.
 *
 * @author Philip Helger
 * @param <IMPLTYPE>
 *        The implementation type
 * @since 4.0.0
 */
public abstract class AbstractCIIToUBL2017Converter <IMPLTYPE extends AbstractCIIToUBL2017Converter <IMPLTYPE>> extends
                                                    AbstractCIIToUBLConverterBase <IMPLTYPE>
{
  /**
   * CII namespace of the D16B aggregate components.
   */
  private static final String NS_RAM = "urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100";

  private static final String ELEMENT_BATCH_ID = "BatchID";
  private static final String ELEMENT_INDIVIDUAL_TRADE_PRODUCT_INSTANCE = "IndividualTradeProductInstance";
  private static final String ELEMENT_SPECIFIED_TRADE_PRODUCT = "SpecifiedTradeProduct";

  /**
   * The elements of the D16B <code>TradeProductType</code> that follow
   * <code>IndividualTradeProductInstance</code>. A relocated <code>BatchID</code> must be inserted
   * before the first of them to remain schema valid.
   */
  private static final Set <String> ELEMENTS_AFTER_INDIVIDUAL_TRADE_PRODUCT_INSTANCE = Set.of ("CertificationEvidenceReferenceReferencedDocument",
                                                                                               "InspectionReferenceReferencedDocument",
                                                                                               "OriginTradeCountry",
                                                                                               "LinearSpatialDimension",
                                                                                               "MinimumLinearSpatialDimension",
                                                                                               "MaximumLinearSpatialDimension",
                                                                                               "ManufacturerTradeParty",
                                                                                               "PresentationSpecifiedBinaryFile",
                                                                                               "MSDSReferenceReferencedDocument",
                                                                                               "AdditionalReferenceReferencedDocument",
                                                                                               "LegalRightsOwnerTradeParty",
                                                                                               "BrandOwnerTradeParty",
                                                                                               "IncludedReferencedProduct",
                                                                                               "InformationNote");

  protected AbstractCIIToUBL2017Converter ()
  {}

  /**
   * Check whether the source document contains a <code>ram:BatchID</code> directly below
   * <code>ram:SpecifiedTradeProduct</code>. This is allowed by the Factur-X/ZUGFeRD EXTENDED profile
   * (BT-X-534) but not by the EN 16931 CII D16B schema, where the only valid location is
   * <code>ram:IndividualTradeProductInstance/ram:BatchID</code>.
   *
   * @param aFile
   *        The source file. May not be <code>null</code>.
   * @return <code>true</code> if at least one such element is present, <code>false</code>
   *         otherwise.
   */
  private static boolean _hasDirectTradeProductBatchID (@NonNull final File aFile)
  {
    try (final InputStream aIS = new FileInputStream (aFile))
    {
      final XMLInputFactory aFactory = XMLInputFactory.newFactory ();
      aFactory.setProperty (XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
      aFactory.setProperty (XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);

      final XMLStreamReader aReader = aFactory.createXMLStreamReader (aIS);
      try
      {
        final Deque <String> aElementStack = new ArrayDeque <> ();
        while (aReader.hasNext ())
        {
          final int nEvent = aReader.next ();
          if (nEvent == XMLStreamConstants.START_ELEMENT)
          {
            if (ELEMENT_BATCH_ID.equals (aReader.getLocalName ()) &&
                ELEMENT_SPECIFIED_TRADE_PRODUCT.equals (aElementStack.peek ()))
              return true;
            aElementStack.push (aReader.getLocalName ());
          }
          else
            if (nEvent == XMLStreamConstants.END_ELEMENT)
              aElementStack.pop ();
        }
      }
      finally
      {
        aReader.close ();
      }
    }
    catch (final Exception ex)
    {
      // Leave error reporting to the regular JAXB reader
    }
    return false;
  }

  /**
   * Parse the source document for normalization. DTDs and external entities are disabled on
   * purpose.
   *
   * @param aFile
   *        The source file. May not be <code>null</code>.
   * @param aErrorList
   *        The error list to fill. May not be <code>null</code>.
   * @return The parsed document or <code>null</code> in case of error.
   */
  @Nullable
  private static Document _parseForNormalization (@NonNull final File aFile, @NonNull final ErrorList aErrorList)
  {
    try
    {
      final DocumentBuilderFactory aFactory = DocumentBuilderFactory.newInstance ();
      aFactory.setNamespaceAware (true);
      aFactory.setXIncludeAware (false);
      aFactory.setExpandEntityReferences (false);
      aFactory.setFeature ("http://apache.org/xml/features/disallow-doctype-decl", true);
      aFactory.setFeature ("http://xml.org/sax/features/external-general-entities", false);
      aFactory.setFeature ("http://xml.org/sax/features/external-parameter-entities", false);

      final DocumentBuilder aBuilder = aFactory.newDocumentBuilder ();
      return aBuilder.parse (aFile);
    }
    catch (final Exception ex)
    {
      aErrorList.add (buildError (null, "Failed to read the CII XML for BatchID normalization: " + ex.getMessage ()));
      return null;
    }
  }

  /**
   * Move every <code>ram:BatchID</code> that is a direct child of
   * <code>ram:SpecifiedTradeProduct</code> into a new
   * <code>ram:IndividualTradeProductInstance</code>, which is the schema valid location in CII
   * D16B. The new instance is inserted at the correct position within the product element.
   *
   * @param aDoc
   *        The document to modify. May not be <code>null</code>.
   */
  private static void _normalizeDirectTradeProductBatchIDs (@NonNull final Document aDoc)
  {
    final NodeList aBatchIDs = aDoc.getElementsByTagNameNS (NS_RAM, ELEMENT_BATCH_ID);
    final List <Node> aDirectBatchIDs = new ArrayList <> ();
    for (int i = 0; i < aBatchIDs.getLength (); i++)
    {
      final Node aBatchID = aBatchIDs.item (i);
      final Node aParent = aBatchID.getParentNode ();
      if (aParent != null &&
          NS_RAM.equals (aParent.getNamespaceURI ()) &&
          ELEMENT_SPECIFIED_TRADE_PRODUCT.equals (aParent.getLocalName ()))
        aDirectBatchIDs.add (aBatchID);
    }

    for (final Node aBatchID : aDirectBatchIDs)
    {
      final Element aProduct = (Element) aBatchID.getParentNode ();
      aProduct.removeChild (aBatchID);

      final Element aInstance = aDoc.createElementNS (NS_RAM,
                                                      "ram:" + ELEMENT_INDIVIDUAL_TRADE_PRODUCT_INSTANCE);
      aInstance.appendChild (aBatchID);

      Node aInsertBefore = null;
      for (Node aChild = aProduct.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
        if (aChild.getNodeType () == Node.ELEMENT_NODE &&
            NS_RAM.equals (aChild.getNamespaceURI ()) &&
            ELEMENTS_AFTER_INDIVIDUAL_TRADE_PRODUCT_INSTANCE.contains (aChild.getLocalName ()))
        {
          aInsertBefore = aChild;
          break;
        }

      if (aInsertBefore != null)
        aProduct.insertBefore (aInstance, aInsertBefore);
      else
        aProduct.appendChild (aInstance);
    }
  }

  @Nullable
  protected static LocalDate parseDate (final un.unece.uncefact.data.standard.unqualifieddatatype._100.DateTimeType.@Nullable DateTimeString aDateObj,
                                        @NonNull final IErrorList aErrorList)
  {
    if (aDateObj == null)
      return null;

    return parseDate (aDateObj.getValue (), aDateObj.getFormat (), aErrorList);
  }

  @Nullable
  protected static LocalDate parseDate (final un.unece.uncefact.data.standard.qualifieddatatype._100.FormattedDateTimeType.@Nullable DateTimeString aDateObj,
                                        @NonNull final IErrorList aErrorList)
  {
    if (aDateObj == null)
      return null;

    return parseDate (aDateObj.getValue (), aDateObj.getFormat (), aErrorList);
  }

  @Nullable
  protected static LocalDate parseDate (final un.unece.uncefact.data.standard.unqualifieddatatype._100.DateType.@Nullable DateString aDateObj,
                                        @NonNull final IErrorList aErrorList)
  {
    if (aDateObj == null)
      return null;

    return parseDate (aDateObj.getValue (), aDateObj.getFormat (), aErrorList);
  }

  @NonNull
  protected static ETriState parseIndicator (@Nullable final IndicatorType aIndicator,
                                             @NonNull final IErrorList aErrorList)
  {
    if (aIndicator == null)
      return ETriState.UNDEFINED;

    return parseIndicator (aIndicator.isIndicator (),
                           aIndicator.getIndicatorString () != null,
                           aIndicator.getIndicatorStringValue (),
                           aIndicator,
                           aErrorList);
  }

  /**
   * Copy all ID parts from a CII ID to a CCTS/UBL ID.<br>
   * Unlike copyName, copyQuantity and copyAmount this is not delegated to
   * AbstractCIIToUBLConverterBase. It copies eight attributes and contains no logic, so a shared
   * variant would need eight consecutive String parameters - and six of them (schemeName,
   * schemeAgencyID, schemeAgencyName, schemeVersionID, schemeDataURI, schemeURI) never occur in the
   * test corpus, so a transposed argument would go unnoticed. The same applies to copyCode below.
   * The duplication is cheaper than that risk.
   *
   * @param aCIIID
   *        CII ID
   * @param aUBLID
   *        UBL ID
   * @return Created UBL ID
   */
  @Nullable
  protected static <T extends com.helger.xsds.ccts.cct.schemamodule.IdentifierType> T copyID (@Nullable final IDType aCIIID,
                                                                                              @NonNull final T aUBLID)
  {
    if (aCIIID == null)
      return null;

    // Avoid empty element
    if (StringHelper.isEmpty (aCIIID.getValue ()))
      return null;

    aUBLID.setValue (aCIIID.getValue ());
    aUBLID.setSchemeID (aCIIID.getSchemeID ());
    aUBLID.setSchemeName (aCIIID.getSchemeName ());
    aUBLID.setSchemeAgencyID (aCIIID.getSchemeAgencyID ());
    aUBLID.setSchemeAgencyName (aCIIID.getSchemeAgencyName ());
    aUBLID.setSchemeVersionID (aCIIID.getSchemeVersionID ());
    aUBLID.setSchemeDataURI (aCIIID.getSchemeDataURI ());
    aUBLID.setSchemeURI (aCIIID.getSchemeURI ());
    return aUBLID;
  }

  @Nullable
  protected static <T extends com.helger.xsds.ccts.cct.schemamodule.TextType> T copyName (@Nullable final TextType aName,
                                                                                          @NonNull final T ret)
  {
    if (aName == null)
      return null;

    return copyName (aName.getValue (), aName.getLanguageID (), aName.getLanguageLocaleID (), ret);
  }

  @Nullable
  protected static <T extends com.helger.xsds.ccts.cct.schemamodule.CodeType> T copyCode (@Nullable final CodeType aCode,
                                                                                          @NonNull final T ret)
  {
    if (aCode == null)
      return null;

    // Avoid empty element
    if (StringHelper.isEmpty (aCode.getValue ()))
      return null;

    ret.setValue (aCode.getValue ());
    ret.setListID (aCode.getListID ());
    ret.setListAgencyID (aCode.getListAgencyID ());
    ret.setListAgencyName (aCode.getListAgencyName ());
    ret.setListName (aCode.getListName ());
    ret.setListVersionID (aCode.getListVersionID ());
    ret.setName (aCode.getName ());
    ret.setLanguageID (aCode.getLanguageID ());
    ret.setListURI (aCode.getListURI ());
    ret.setListSchemeURI (aCode.getListSchemeURI ());
    return ret;
  }

  @Nullable
  protected static <T extends com.helger.xsds.ccts.cct.schemamodule.QuantityType> T copyQuantity (@Nullable final QuantityType aQuantity,
                                                                                                  @NonNull final T ret)
  {
    if (aQuantity == null)
      return null;

    return copyQuantity (aQuantity.getValue (),
                         aQuantity.getUnitCode (),
                         aQuantity.getUnitCodeListID (),
                         aQuantity.getUnitCodeListAgencyID (),
                         aQuantity.getUnitCodeListAgencyName (),
                         ret);
  }

  @Nullable
  protected static <T extends com.helger.xsds.ccts.cct.schemamodule.AmountType> T copyAmount (@Nullable final AmountType aAmount,
                                                                                              @NonNull final T ret,
                                                                                              @Nullable final String sDefaultCurrencyCode)
  {
    if (aAmount == null)
      return null;

    return copyAmount (aAmount.getValue (),
                       aAmount.getCurrencyID (),
                       aAmount.getCurrencyCodeListVersionID (),
                       ret,
                       sDefaultCurrencyCode);
  }

  protected static boolean canUseGlobalID (@NonNull final TradePartyType aParty)
  {
    // GloablID, if global identifier exists and can be stated in @schemeID, ID
    // else
    if (aParty.hasGlobalIDEntries ())
      for (final IDType aID : aParty.getGlobalID ())
        if (isUsableGlobalID (aID.getValue (), aID.getSchemeID ()))
          return true;
    return false;
  }

  @NonNull
  protected static ICommonsList <IDType> getAllUsableGlobalIDs (@NonNull final TradePartyType aParty)
  {
    return CommonsArrayList.createFiltered (aParty.getGlobalID (),
                                            x -> isUsableGlobalID (x.getValue (), x.getSchemeID ()));
  }

  @NonNull
  protected static ETriState isInvoiceType (@NonNull final CrossIndustryInvoiceType aCIIInvoice,
                                            @NonNull final IErrorList aErrorList)
  {
    // BT-3 Invoice type code
    final ExchangedDocumentType aExchangedDoc = aCIIInvoice.getExchangedDocument ();
    final String sTypeCode = aExchangedDoc == null ? null : aExchangedDoc.getTypeCodeValue ();

    // BT-115 Amount due for payment
    final SupplyChainTradeTransactionType aTransaction = aCIIInvoice.getSupplyChainTradeTransaction ();
    final HeaderTradeSettlementType aSettlement = aTransaction == null ? null
                                                                       : aTransaction.getApplicableHeaderTradeSettlement ();
    final TradeSettlementHeaderMonetarySummationType aTotal = aSettlement == null ? null
                                                                                  : aSettlement.getSpecifiedTradeSettlementHeaderMonetarySummation ();
    final AmountType aDuePayable = aTotal == null || aTotal.hasNoDuePayableAmountEntries () ? null
                                                                                            : aTotal.getDuePayableAmount ()
                                                                                                    .get (0);

    return isInvoiceType (sTypeCode, aDuePayable == null ? null : aDuePayable.getValue (), aDuePayable, aErrorList);
  }

  /**
   * Convert CII to UBL
   *
   * @param aFile
   *        Source file with CII to be parsed. May not be <code>null</code>.
   * @param aErrorList
   *        Error list to be filled. May not be <code>null</code>.
   * @return The parsed Invoice or CreditNote as UBL 2.x. May be <code>null</code> in case of error.
   */
  @Override
  @Nullable
  public Serializable convertCIItoUBL (@NonNull final File aFile, @NonNull final ErrorList aErrorList)
  {
    // Parse XML and convert to domain model
    final var aMarshaller = new CIID16BCrossIndustryInvoiceTypeMarshaller ().setValidationEventHandler (new WrappedCollectingValidationEventHandler (aErrorList));
    CrossIndustryInvoiceType aCIIInvoice;

    if (_hasDirectTradeProductBatchID (aFile))
    {
      // Factur-X/ZUGFeRD EXTENDED allows ram:BatchID directly below ram:SpecifiedTradeProduct,
      // but CII D16B only knows it below ram:IndividualTradeProductInstance. Normalize the
      // document before schema validation so no information is lost.
      final Document aDoc = _parseForNormalization (aFile, aErrorList);
      if (aDoc == null)
        return null;
      _normalizeDirectTradeProductBatchIDs (aDoc);
      aCIIInvoice = aMarshaller.read (aDoc);
    }
    else
      aCIIInvoice = aMarshaller.read (aFile);

    if (aCIIInvoice == null)
      return null;

    return convertCIItoUBL (aCIIInvoice, aErrorList);
  }

  /**
   * Convert CII to UBL
   *
   * @param aCIIInvoice
   *        The CII invoice to be converted. May not be <code>null</code>. Ideally this is a valid
   *        CII invoice only and not some handcrafted domain object.
   * @param aErrorList
   *        Error list to be filled. May not be <code>null</code>.
   * @return The parsed {@link InvoiceType} or {@link CreditNoteType}. May be <code>null</code> in
   *         case of error.
   */
  @Nullable
  public abstract Serializable convertCIItoUBL (@NonNull CrossIndustryInvoiceType aCIIInvoice,
                                                @NonNull ErrorList aErrorList);
}
