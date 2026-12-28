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
package com.helger.en16931.cii2ubl.en2026;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.equals.EqualsHelper;
import com.helger.base.numeric.BigHelper;
import com.helger.base.state.ETriState;
import com.helger.base.string.StringHelper;
import com.helger.collection.CollectionFind;
import com.helger.datetime.xml.XMLOffsetDateTime;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.diagnostics.error.list.IErrorList;
import com.helger.en16931.basics.EEN16931DateFormatCode;
import com.helger.en16931.basics.EEN16931Edition;
import com.helger.en16931.basics.codelist.EEN16931TaxSchemeCode;
import com.helger.en16931.basics.codelist.EN16931CodeLists;

import oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_25.*;
import oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.*;
import oasis.names.specification.ubl.schema.xsd.creditnote_25.CreditNoteType;
import oasis.names.specification.ubl.schema.xsd.invoice_25.InvoiceType;
import un.unece.uncefact.data.standard.cii.d25a.CrossIndustryInvoiceType;
import un.unece.uncefact.data.standard.cii.d25a.qdt.FormattedDateTimeType;
import un.unece.uncefact.data.standard.cii.d25a.rabie.*;
import un.unece.uncefact.data.standard.cii.d25a.udt.AmountType;
import un.unece.uncefact.data.standard.cii.d25a.udt.BinaryObjectType;
import un.unece.uncefact.data.standard.cii.d25a.udt.CodeType;
import un.unece.uncefact.data.standard.cii.d25a.udt.DateTimeType;
import un.unece.uncefact.data.standard.cii.d25a.udt.IDType;
import un.unece.uncefact.data.standard.cii.d25a.udt.QuantityType;
import un.unece.uncefact.data.standard.cii.d25a.udt.TextType;

/**
 * CII D25A to UBL 2.5 converter, following the EN 16931:2026 syntax binding.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class CIID25AToUBL25Converter extends AbstractCIIToUBL2026Converter <CIID25AToUBL25Converter>
{
  /** cbc:UBLVersionID - the UBL version this EN 16931 edition prescribes */
  private static final String UBL_VERSION = EEN16931Edition.EN2026.getUBLSyntaxVersion ();
  /**
   * BT-32-2 National tax code - a fixed value since EN 16931:2026
   *
   * @deprecated Since 4.0.1 - use {@link EEN16931TaxSchemeCode#LOC} of en16931-basics, or
   *             {@link EN16931CodeLists#mapTaxSchemeCodeCIIToUBL(String)} to derive it from the CII
   *             scheme identifier.
   */
  @Deprecated (forRemoval = true, since = "4.0.1")
  public static final String NATIONAL_TAX_SCHEME = EEN16931TaxSchemeCode.LOC.getUBLCode ();
  /**
   * BT-177-1 / BT-193-1 list identifier of the non-VAT tax code (UNTDID 5153). It is the only value
   * that distinguishes BT-177 from BT-105 and BT-193 from BT-145.
   *
   * @deprecated Since 4.0.1 - use {@link EN16931CodeLists#NON_VAT_TAX_CODE_LIST_ID} of
   *             en16931-basics.
   */
  @Deprecated (forRemoval = true, since = "4.0.1")
  public static final String NON_VAT_TAX_CODE_LIST_ID = EN16931CodeLists.NON_VAT_TAX_CODE_LIST_ID;
  /**
   * BT-122-1-1 Supporting document reference document type list
   *
   * @deprecated Since 4.0.1 - use {@link EN16931CodeLists#DOCUMENT_TYPE_CODE_LIST_ID} of
   *             en16931-basics.
   */
  @Deprecated (forRemoval = true, since = "4.0.1")
  public static final String SUPPORTING_DOCUMENT_TYPE_CODE_LIST_ID = EN16931CodeLists.DOCUMENT_TYPE_CODE_LIST_ID;

  public CIID25AToUBL25Converter ()
  {}

  private static oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.@Nullable IDType _copyID (@Nullable final IDType aCIIID)
  {
    return copyID (aCIIID, new oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.IDType ());
  }

  // BG-1: BT-21 Invoice note subject code + BT-22 Invoice note
  // Since UBL 2.5 this is the dedicated cac:Annotation element, so the EN 16931:2017 workaround of
  // embedding BT-21 as a "#code#" prefix into cbc:Note is no longer needed.
  @Nullable
  private static AnnotationType _copyAnnotation (final un.unece.uncefact.data.standard.cii.d25a.rabie.@Nullable NoteType aNote)
  {
    if (aNote == null)
      return null;

    final AnnotationType aUBLAnnotation = new AnnotationType ();

    // BT-21 - CII D25A: SubjectCode is a 0..n element
    if (aNote.hasSubjectCodeEntries ())
      ifNotEmpty (aNote.getSubjectCodeAtIndex (0).getValue (), aUBLAnnotation::setSubjectCode);

    // BT-22
    final StringBuilder aSB = new StringBuilder ();
    for (final TextType aText : aNote.getContent ())
    {
      if (aSB.length () > 0)
        aSB.append ('\n');
      aSB.append (aText.getValue ());
    }
    if (aSB.length () == 0 && aUBLAnnotation.getSubjectCode () == null)
      return null;

    aUBLAnnotation.addAnnotationContent (new AnnotationContentType (aSB.toString ()));
    return aUBLAnnotation;
  }

  private static oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.@Nullable NoteType _copyNote (@Nullable final TextType aText)
  {
    return copyName (aText, new oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.NoteType ());
  }

  // BT-127 Invoice line note - unlike BG-1 this has no subject code counterpart
  private static oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.@Nullable NoteType _copyLineNote (final un.unece.uncefact.data.standard.cii.d25a.rabie.@Nullable NoteType aNote)
  {
    if (aNote == null)
      return null;

    final StringBuilder aSB = new StringBuilder ();
    for (final TextType aText : aNote.getContent ())
    {
      if (aSB.length () > 0)
        aSB.append ('\n');
      aSB.append (aText.getValue ());
    }
    if (aSB.length () == 0)
      return null;

    final oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.NoteType aUBLNote = new oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.NoteType ();
    aUBLNote.setValue (aSB.toString ());
    return aUBLNote;
  }

  // BG-3/BG-24: Document reference conversion
  // Used for BT-25/BT-26 (preceding invoice), BT-122/BT-123/BT-124/BT-125/BT-125-1/BT-125-2
  // (additional supporting docs),
  // BT-15 (receiving advice), BT-16 (despatch advice), BT-12 (contract), BT-17 (tender/lot),
  // BT-18/BT-18-1 (invoiced object),
  // BT-128/BT-128-1 (line object)
  @Nullable
  private static DocumentReferenceType _convertDocumentReference (@Nullable final ReferencedDocumentType aRD,
                                                                  @NonNull final IErrorList aErrorList)
  {
    if (aRD == null)
      return null;

    final String sID = aRD.getIssuerAssignedIDValue ();
    if (StringHelper.isEmpty (sID))
      return null;

    final DocumentReferenceType ret = new DocumentReferenceType ();
    // BT-122/BT-25/BT-18 ID value is a mandatory field
    // BT-18-1/BT-128-1 scheme ID
    ret.setID (sID).setSchemeID (aRD.getReferenceTypeCodeValue ());

    // BT-18-2/BT-128-2 Invoiced object identifier type code (fixed value "130")
    if (EN16931CodeLists.isValidDocumentReferenceTypeCode (aRD.getTypeCodeValue ()))
      ret.setDocumentTypeCode (aRD.getTypeCodeValue ());

    // BT-26 Preceding Invoice issue date is optional
    final FormattedDateTimeType aFDT = aRD.getFormattedIssueDateTime ();
    if (aFDT != null)
      ret.setIssueDate (parseDate (aFDT.getDateTimeString (), aErrorList));

    // BT-123 Supporting document description is optional
    for (final TextType aItem : aRD.getName ())
    {
      final DocumentDescriptionType aUBLDocDesc = new DocumentDescriptionType ();
      aUBLDocDesc.setValue (aItem.getValue ());
      aUBLDocDesc.setLanguageID (aItem.getLanguageID ());
      aUBLDocDesc.setLanguageLocaleID (aItem.getLanguageLocaleID ());
      ret.addDocumentDescription (aUBLDocDesc);
    }

    // BT-125 Attached document (0..1 for CII)
    if (aRD.getAttachmentBinaryObjectCount () > 0)
    {
      final BinaryObjectType aBinObj = aRD.getAttachmentBinaryObjectAtIndex (0);

      final AttachmentType aUBLAttachment = new AttachmentType ();
      final EmbeddedDocumentBinaryObjectType aEmbeddedDoc = new EmbeddedDocumentBinaryObjectType ();
      // BT-125-1 Attached document Mime code
      aEmbeddedDoc.setMimeCode (aBinObj.getMimeCode ());
      // BT-125-2 Attached document Filename
      aEmbeddedDoc.setFilename (aBinObj.getFilename ());
      aEmbeddedDoc.setValue (aBinObj.getValue ());
      aUBLAttachment.setEmbeddedDocumentBinaryObject (aEmbeddedDoc);

      ret.setAttachment (aUBLAttachment);
    }

    // BT-124 External document location
    final String sURI = aRD.getURIIDValue ();
    if (StringHelper.isNotEmpty (sURI))
    {
      AttachmentType aUBLAttachment = ret.getAttachment ();
      if (aUBLAttachment == null)
      {
        aUBLAttachment = new AttachmentType ();
        ret.setAttachment (aUBLAttachment);
      }

      final ExternalReferenceType aUBLExtRef = new ExternalReferenceType ();
      aUBLExtRef.setURI (sURI);
      aUBLAttachment.setExternalReference (aUBLExtRef);
    }

    return ret;
  }

  // Converts the postal address of BG-5/BG-8/BG-12/BG-15 and BG-38
  @NonNull
  private static AddressType _convertPostalAddress (@NonNull final TradeAddressType aPostalAddress)
  {
    final AddressType ret = new AddressType ();
    // BT-35/BT-50/BT-64/BT-75/BT-203 Address line 1
    if (StringHelper.isNotEmpty (aPostalAddress.getLineOneValue ()))
      ret.addStreetName (new StreetNameType (aPostalAddress.getLineOneValue ()));
    // BT-36/BT-51/BT-65/BT-76/BT-204 Address line 2
    if (StringHelper.isNotEmpty (aPostalAddress.getLineTwoValue ()))
      ret.addAdditionalStreetName (new AdditionalStreetNameType (aPostalAddress.getLineTwoValue ()));
    // BT-162/BT-163/BT-164/BT-165/BT-205 Address line 3
    if (StringHelper.isNotEmpty (aPostalAddress.getLineThreeValue ()))
    {
      final AddressLineType aUBLAddressLine = new AddressLineType ();
      aUBLAddressLine.addLine (new LineType (aPostalAddress.getLineThreeValue ()));
      ret.addAddressLine (aUBLAddressLine);
    }
    // BT-37/BT-52/BT-66/BT-77/BT-206 City
    if (StringHelper.isNotEmpty (aPostalAddress.getCityNameValue ()))
      ret.addCityName (new CityNameType (aPostalAddress.getCityNameValue ()));
    // BT-38/BT-53/BT-67/BT-78/BT-207 Post code
    if (StringHelper.isNotEmpty (aPostalAddress.getPostcodeCodeValue ()))
      ret.addPostalZone (new PostalZoneType (aPostalAddress.getPostcodeCodeValue ()));
    // BT-39/BT-54/BT-68/BT-79/BT-208 Country subdivision
    if (aPostalAddress.hasCountrySubDivisionNameEntries ())
      ret.addCountrySubentity (new CountrySubentityType (aPostalAddress.getCountrySubDivisionNameAtIndex (0)
                                                                       .getValue ()));
    // BT-40/BT-55/BT-69/BT-80/BT-209 Country code
    if (StringHelper.isNotEmpty (aPostalAddress.getCountryIDValue ()))
    {
      final CountryType aUBLCountry = new CountryType ();
      aUBLCountry.setIdentificationCode (aPostalAddress.getCountryIDValue ());
      ret.setCountry (aUBLCountry);
    }
    return ret;
  }

  private static oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.@Nullable IDType _extractFirstPartyID (@NonNull final TradePartyType aParty)
  {
    final IDType aID;
    if (canUseGlobalID (aParty))
    {
      // Use the first matching one
      aID = getAllUsableGlobalIDs (aParty).getFirstOrNull ();
    }
    else
      if (aParty.hasIDEntries ())
        aID = aParty.getIDAtIndex (0);
      else
        aID = null;

    return aID == null ? null : _copyID (aID);
  }

  private static void _extractAllPartyIDs (@NonNull final TradePartyType aParty,
                                           @NonNull final Consumer <? super oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.IDType> aIDConsumer)
  {
    if (canUseGlobalID (aParty))
      getAllUsableGlobalIDs (aParty).forEach (x -> aIDConsumer.accept (_copyID (x)));
    else
      for (final IDType aID : aParty.getID ())
        aIDConsumer.accept (_copyID (aID));
  }

  private static void _addPartyID (final oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.@Nullable IDType aUBLID,
                                   @NonNull final PartyType aParty)
  {
    if (aUBLID != null)
    {
      // Avoid duplicate IDs
      if (!CollectionFind.containsAny (aParty.getPartyIdentification (), x -> EqualsHelper.equals (aUBLID, x.getID ())))
      {
        final PartyIdentificationType aUBLPartyIdentification = new PartyIdentificationType ();
        aUBLPartyIdentification.setID (aUBLID);
        aParty.addPartyIdentification (aUBLPartyIdentification);
      }
    }
  }

  @NonNull
  private static PartyType _convertParty (@NonNull final TradePartyType aParty,
                                          final boolean bMultiID,
                                          final boolean bUseLegalEntityName)
  {
    final PartyType ret = new PartyType ();

    // BT-34/BT-34-1/BT-49/BT-49-1 Electronic address
    if (aParty.hasURIUniversalCommunicationEntries ())
    {
      final UniversalCommunicationType UC = aParty.getURIUniversalCommunicationAtIndex (0);
      ret.setEndpointID (copyID (UC.getURIID (), new EndpointIDType ()));
    }

    // BT-29/BT-29-1/BT-46/BT-46-1/BT-60/BT-60-1/BT-71/BT-71-1 Party identifier
    if (bMultiID)
      _extractAllPartyIDs (aParty, x -> _addPartyID (x, ret));
    else
      _addPartyID (_extractFirstPartyID (aParty), ret);

    // BT-27/BT-44/BT-59/BT-62/BT-70 Party name
    final TextType aName = aParty.getName ();
    if (aName != null && StringHelper.isNotEmpty (aName.getValue ()))
    {
      // Some map to PartyLegalEntity some to PartyName
      if (bUseLegalEntityName)
      {
        final PartyLegalEntityType aUBLPartyLegalEntity = new PartyLegalEntityType ();
        aUBLPartyLegalEntity.setRegistrationName (aName.getValue ());
        ret.addPartyLegalEntity (aUBLPartyLegalEntity);
      }
      else
      {
        final PartyNameType aUBLPartyName = new PartyNameType ();
        aUBLPartyName.setName (copyName (aName, new NameType ()));
        if (aUBLPartyName.getName () != null)
          ret.addPartyName (aUBLPartyName);
      }
    }

    final TradeAddressType aPostalAddress = aParty.getPostalTradeAddress ();
    if (aPostalAddress != null)
    {
      ret.setPostalAddress (_convertPostalAddress (aPostalAddress));
    }

    return ret;
  }

  // BT-31/BT-32/BT-48/BT-63 Tax registration
  @NonNull
  private PartyTaxSchemeType _convertPartyTaxScheme (@NonNull final TaxRegistrationType aTaxRegistration)
  {
    if (aTaxRegistration.getID () == null)
      return null;

    final PartyTaxSchemeType aUBLPartyTaxScheme = new PartyTaxSchemeType ();
    aUBLPartyTaxScheme.setCompanyID (aTaxRegistration.getIDValue ());

    // BT-31-1/BT-32-1/BT-48-1/BT-63-1 Scheme identifier of the tax registration
    String sSchemeID = aTaxRegistration.getID ().getSchemeID ();
    if (StringHelper.isEmpty (sSchemeID))
      sSchemeID = getVATScheme ();
    else
    {
      // BT-31-2: CII "VA" is the VAT identifier. It is not taken from the code list, because the
      // UBL value is configurable - special case CII validation artefacts 1.0.0 and 1.2.0
      if (EEN16931TaxSchemeCode.VAT.getCIICode ().equals (sSchemeID))
        sSchemeID = getVATScheme ();
      else
        // BT-32-2: since EN 16931:2026 the national tax code is the fixed value "LOC", which the
        // code list derives from the CII scheme identifier "FC". EN 16931:2017 used "any value
        // except VAT" instead, and an unknown code is passed through unchanged.
        sSchemeID = EN16931CodeLists.mapTaxSchemeCodeCIIToUBL (sSchemeID);
    }

    // BT-31-2/BT-48-2/BT-63-2 VAT tax code respectively BT-32-2 national tax code
    final TaxSchemeType aUBLTaxScheme = new TaxSchemeType ();
    aUBLTaxScheme.setID (sSchemeID);
    aUBLPartyTaxScheme.setTaxScheme (aUBLTaxScheme);
    return aUBLPartyTaxScheme;
  }

  // BT-28/BT-30/BT-30-1/BT-33/BT-45/BT-47/BT-47-1/BT-61/BT-61-1 Party legal entity
  private static void _convertPartyLegalEntity (@NonNull final TradePartyType aTradeParty,
                                                @NonNull final PartyType aUBLParty)
  {
    final PartyLegalEntityType aUBLPartyLegalEntity;
    final boolean bExistingLegalEntity;
    if (aUBLParty.hasPartyLegalEntityEntries ())
    {
      aUBLPartyLegalEntity = aUBLParty.getPartyLegalEntityAtIndex (0);
      bExistingLegalEntity = true;
    }
    else
    {
      aUBLPartyLegalEntity = new PartyLegalEntityType ();
      bExistingLegalEntity = false;
    }

    final LegalOrganizationType aSLO = aTradeParty.getSpecifiedLegalOrganization ();
    if (aSLO != null)
    {
      // BT-28/BT-45 Trading name
      if (StringHelper.isNotEmpty (aSLO.getTradingBusinessNameValue ()))
      {
        final PartyNameType aUBLPartyName = new PartyNameType ();
        aUBLPartyName.setName (aSLO.getTradingBusinessNameValue ());
        if (aUBLPartyName.getName () != null)
          aUBLParty.addPartyName (aUBLPartyName);
      }

      // BT-30/BT-30-1/BT-47/BT-47-1/BT-61/BT-61-1 Legal registration identifier
      aUBLPartyLegalEntity.setCompanyID (copyID (aSLO.getID (), new CompanyIDType ()));
    }

    // BT-33 Seller additional legal information
    // UBL 2.5 supports multiple of them
    for (final TextType aDesc : aTradeParty.getDescription ())
      if (StringHelper.isNotEmpty (aDesc.getValue ()))
        aUBLPartyLegalEntity.addCompanyLegalForm (new CompanyLegalFormType (aDesc.getValue ()));

    if (aUBLPartyLegalEntity.getRegistrationName () == null &&
        !aUBLParty.hasPartyNameEntries () &&
        StringHelper.isNotEmpty (aTradeParty.getNameValue ()))
    {
      // Mandatory field according to Schematron (for Seller/Buyer only)
      // UBL-CR-275 forbids RegistrationName on PayeeParty
      aUBLPartyLegalEntity.setRegistrationName (aTradeParty.getNameValue ());
    }

    // Only add if it has content — avoid empty PartyLegalEntity on Payee
    if (!bExistingLegalEntity)
    {
      if (aUBLPartyLegalEntity.getRegistrationName () != null ||
          aUBLPartyLegalEntity.getCompanyID () != null ||
          !aUBLPartyLegalEntity.getCompanyLegalForm ().isEmpty ())
        aUBLParty.addPartyLegalEntity (aUBLPartyLegalEntity);
    }
  }

  // BG-6/BG-9 Contact
  @Nullable
  private static ContactType _convertContact (@NonNull final TradePartyType aTradeParty)
  {
    if (!aTradeParty.hasDefinedTradeContactEntries ())
      return null;

    final TradeContactType aDTC = aTradeParty.getDefinedTradeContactAtIndex (0);
    final ContactType aUBLContact = new ContactType ();

    // BT-41/BT-56 Contact point
    aUBLContact.setName (copyName (aDTC.getPersonName (), new NameType ()));
    if (aUBLContact.getNameValue () == null)
    {
      // BT-41/BT-56 fallback to department name
      aUBLContact.setName (copyName (aDTC.getDepartmentName (), new NameType ()));
    }

    // BT-42/BT-57 Contact telephone number
    final UniversalCommunicationType aTel = aDTC.getTelephoneUniversalCommunication ();
    if (aTel != null)
      ifNotEmpty (aTel.getCompleteNumberValue (), aUBLContact::setTelephone);

    // BT-43/BT-58 Contact email address
    final UniversalCommunicationType aEmail = aDTC.getEmailURIUniversalCommunication ();
    if (aEmail != null)
      ifNotEmpty (aEmail.getURIIDValue (), aUBLContact::setElectronicMail);

    if (aUBLContact.getName () == null &&
        aUBLContact.getTelephone () == null &&
        aUBLContact.getElectronicMail () == null)
      return null;
    return aUBLContact;
  }

  private static oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.@Nullable AmountType _copyAmount (@Nullable final AmountType aAmount,
                                                                                                                     @Nullable final String sDefaultCurrencyCode)
  {
    return copyAmount (aAmount,
                       new oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.AmountType (),
                       sDefaultCurrencyCode);
  }

  // BG-20/BG-21/BG-27/BG-28 Allowance/Charge details
  private void _copyAllowanceCharge (@NonNull final TradeAllowanceChargeType aAllowanceCharge,
                                     @NonNull final AllowanceChargeType aUBLAllowanceCharge,
                                     @Nullable final String sDefaultCurrencyCode)
  {
    // BT-98/BT-105/BT-140/BT-145 Reason code
    // BT-177/BT-177-1 and BT-193/BT-193-1 (non-VAT tax code, new in EN 16931:2026) share this
    // element with BT-105/BT-145 and are told apart by @listID="5153".
    // Note: the CII schema declares a default of "4465_AllowanceChargeReasonCode" for @listID and
    // "6" for @listAgencyID, so JAXB always reports a value. Only the fixed value "5153" of
    // BT-177-1 / BT-193-1 may be carried over, otherwise every BT-105 would get a bogus list ID.
    if (StringHelper.isNotEmpty (aAllowanceCharge.getReasonCodeValue ()))
    {
      final AllowanceChargeReasonCodeType aUBLReasonCode = new AllowanceChargeReasonCodeType ();
      aUBLReasonCode.setValue (aAllowanceCharge.getReasonCodeValue ());
      if (aAllowanceCharge.getReasonCode () != null &&
          EN16931CodeLists.NON_VAT_TAX_CODE_LIST_ID.equals (aAllowanceCharge.getReasonCode ().getListID ()))
      {
        aUBLReasonCode.setListID (EN16931CodeLists.NON_VAT_TAX_CODE_LIST_ID);
        aUBLReasonCode.setListAgencyID (aAllowanceCharge.getReasonCode ().getListAgencyID ());
      }
      aUBLAllowanceCharge.setAllowanceChargeReasonCode (aUBLReasonCode);
    }

    // BT-97/BT-104/BT-139/BT-144 Reason
    if (aAllowanceCharge.getReason () != null)
    {
      final AllowanceChargeReasonType aUBLReason = new AllowanceChargeReasonType ();
      aUBLReason.setValue (aAllowanceCharge.getReasonValue ());
      aUBLAllowanceCharge.addAllowanceChargeReason (aUBLReason);
    }
    // BT-94/BT-101/BT-138/BT-143 Percentage
    if (aAllowanceCharge.getCalculationPercent () != null)
    {
      // UBL requires values between 0 and 100
      aUBLAllowanceCharge.setMultiplierFactorNumeric (aAllowanceCharge.getCalculationPercentValue ());
    }
    // BT-92/BT-99/BT-136/BT-141 Amount
    if (aAllowanceCharge.hasActualAmountEntries ())
    {
      aUBLAllowanceCharge.setAmount (_copyAmount (aAllowanceCharge.getActualAmountAtIndex (0), sDefaultCurrencyCode));
    }

    // BT-93/BT-100/BT-137/BT-142 Base amount
    aUBLAllowanceCharge.setBaseAmount (copyAmount (aAllowanceCharge.getBasisAmount (),
                                                   new BaseAmountType (),
                                                   sDefaultCurrencyCode));

    // BT-95/BT-102 VAT category code, BT-96/BT-103 VAT rate and
    // BT-95-1/BT-102-1 the fixed VAT tax code
    // (not applicable for line-level BG-27/BG-28)
    for (final TradeTaxType aTradeTax : aAllowanceCharge.getCategoryTradeTax ())
    {
      final TaxCategoryType aUBLTaxCategory = new TaxCategoryType ();
      aUBLTaxCategory.setID (aTradeTax.getCategoryCodeValue ());
      if (aTradeTax.getRateApplicablePercentValue () != null)
        aUBLTaxCategory.setPercent (BigHelper.getWithoutTrailingZeroes (aTradeTax.getRateApplicablePercentValue ()));

      // BT-173/BT-175 Exemption reason text - new in EN 16931:2026
      ifNotEmpty (aTradeTax.getExemptionReasonValue (),
                  x -> aUBLTaxCategory.addTaxExemptionReason (new TaxExemptionReasonType (x)));
      // BT-174/BT-176 VAT exemption reason and specification code - new in EN 16931:2026
      ifNotEmpty (aTradeTax.getExemptionReasonCodeValue (), aUBLTaxCategory::setTaxExemptionReasonCode);
      // BT-213/BT-214 Goods/services code - new in EN 16931:2026
      ifNotEmpty (aTradeTax.getSupplyTypeCodeValue (), aUBLTaxCategory::setSupplyTypeCode);

      final TaxSchemeType aUBLTaxScheme = new TaxSchemeType ();
      aUBLTaxScheme.setID (getVATScheme ());
      aUBLTaxCategory.setTaxScheme (aUBLTaxScheme);
      aUBLAllowanceCharge.addTaxCategory (aUBLTaxCategory);
    }
  }

  private void _convertPaymentMeans (@NonNull final HeaderTradeSettlementType aHeaderSettlement,
                                     @NonNull final TradeSettlementPaymentMeansType aPaymentMeans,
                                     @NonNull final Consumer <oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.IDType> aSellerIDHandler,
                                     @NonNull final Consumer <PaymentMeansType> aPaymentMeansSuccessHandler,
                                     @NonNull final ErrorList aErrorList)
  {
    final String sTypeCode = aPaymentMeans.getTypeCodeValue ();

    final PaymentMeansType aUBLPaymentMeans = new PaymentMeansType ();
    final PaymentMeansCodeType aUBLPaymentMeansCode = new PaymentMeansCodeType ();

    // BG-16 PAYMENT INSTRUCTIONS
    // BT-81 TypeCode is mandatory
    aUBLPaymentMeansCode.setValue (sTypeCode);

    // BT-82
    if (aPaymentMeans.hasInformationEntries ())
      aUBLPaymentMeansCode.setName (aPaymentMeans.getInformationAtIndex (0).getValue ());

    // BT-83
    aUBLPaymentMeans.setPaymentMeansCode (aUBLPaymentMeansCode);

    for (final TextType aPaymentRef : aHeaderSettlement.getPaymentReference ())
    {
      final PaymentIDType aUBLPaymentID = new PaymentIDType ();
      aUBLPaymentID.setValue (aPaymentRef.getValue ());
      aUBLPaymentMeans.addPaymentID (aUBLPaymentID);
    }

    // BG-17 CREDIT TRANSFER
    // CII D25A: PayeePartyCreditorFinancialAccount is a 0..n element
    final CreditorFinancialAccountType aPayeeCreditorAccount = aPaymentMeans.hasPayeePartyCreditorFinancialAccountEntries () ? aPaymentMeans.getPayeePartyCreditorFinancialAccountAtIndex (0)
                                                                                                                             : null;
    // The account of the payee is BT-84 whatever BT-81 says - XRechnung e.g. uses it with "1"
    // (Instrument not defined). For the other codes it is only taken if it has an identifier, as BT-84
    // is mandatory in BG-17. CII keeps it apart from the account of the payer (BT-91), so this does not
    // mix up the two (#7)
    final boolean bIsBG17 = aPayeeCreditorAccount != null &&
                            (EN16931CodeLists.isPaymentMeansCodeCreditTransfer (sTypeCode) ||
                             StringHelper.isNotEmpty (aPayeeCreditorAccount.getIBANIDValue ()) ||
                             StringHelper.isNotEmpty (aPayeeCreditorAccount.getProprietaryIDValue ()));
    if (bIsBG17)
    {
      final FinancialAccountType aUBLFinancialAccount = new FinancialAccountType ();

      // BT-84 mandatory
      // ID/@scheme ID must be empty for the EN16931 Schematrons
      aUBLFinancialAccount.setID (_copyID (aPayeeCreditorAccount.getIBANID ()));
      if (aUBLFinancialAccount.getID () == null)
        aUBLFinancialAccount.setID (_copyID (aPayeeCreditorAccount.getProprietaryID ()));

      // BT-85
      aUBLFinancialAccount.setName (copyName (aPayeeCreditorAccount.getAccountName (), new NameType ()));

      // BT-86
      final CreditorFinancialInstitutionType aInstitution = aPaymentMeans.getPayeeSpecifiedCreditorFinancialInstitution ();
      if (aInstitution != null)
      {
        final BranchType aUBLBranch = new BranchType ();
        aUBLBranch.setID (_copyID (aInstitution.getBICID ()));
        if (aUBLBranch.getID () != null)
          aUBLFinancialAccount.setFinancialInstitutionBranch (aUBLBranch);
      }

      aUBLPaymentMeans.setPayeeFinancialAccount (aUBLFinancialAccount);
    }

    // BG-18 PAYMENT CARD INFORMATION
    final boolean bIsBG18 = EN16931CodeLists.isPaymentMeansCodePaymentCard (sTypeCode);
    if (bIsBG18)
    {
      final TradeSettlementFinancialCardType aCard = aPaymentMeans.getApplicableTradeSettlementFinancialCard ();
      if (aCard == null)
        aErrorList.add (buildWarn (null,
                                    "The element 'ApplicableTradeSettlementFinancialCard' is missing for Payment Card Information - skipping BG-18 in the UBL output"));
      else
      {
        final CardAccountType aUBLCardAccount = new CardAccountType ();

        // BT-87 mandatory
        aUBLCardAccount.setPrimaryAccountNumberID (copyID (aCard.getID (), new PrimaryAccountNumberIDType ()));

        // No CII field present
        if (StringHelper.isNotEmpty (getCardAccountNetworkID ()))
          aUBLCardAccount.setNetworkID (getCardAccountNetworkID ());

        // BT-88
        if (StringHelper.isNotEmpty (aCard.getCardholderNameValue ()))
          aUBLCardAccount.setHolderName (aCard.getCardholderNameValue ());

        if (StringHelper.isEmpty (aUBLCardAccount.getPrimaryAccountNumberIDValue ()))
          aErrorList.add (buildError (null, "The Payment card primary account number is missing"));
        else
          if (StringHelper.isEmpty (aUBLCardAccount.getNetworkIDValue ()))
            aErrorList.add (buildError (null, "The Payment card network ID is missing"));
          else
          {
            // UBL 2.5 supports multiple
            aUBLPaymentMeans.addCardAccount (aUBLCardAccount);
          }
      }
    }

    // BG-19 DIRECT DEBIT
    final boolean bIsBG19 = EN16931CodeLists.isPaymentMeansCodeDirectDebit (sTypeCode);
    if (bIsBG19)
    {
      final PaymentMandateType aUBLPaymentMandate = new PaymentMandateType ();

      // BT-89
      for (final TradePaymentTermsType aPaymentTerms : aHeaderSettlement.getSpecifiedTradePaymentTerms ())
        if (aPaymentTerms.hasDirectDebitMandateIDEntries ())
        {
          aUBLPaymentMandate.setID (_copyID (aPaymentTerms.getDirectDebitMandateIDAtIndex (0)));
          if (aUBLPaymentMandate.getID () != null)
            break;
        }

      // BT-90 Bank assigned creditor identifier
      // CII has a dedicated CreditorReferenceID element.
      // In UBL it is placed as a PartyIdentification/ID on the Payee (if
      // present) or the Seller. BT-90-1 requires @schemeID="SEPA", which is
      // EN 16931 Schematron to distinguish it from regular BT-29 identifiers.
      // Only mapped for BG-19 direct debit — EN 16931 defines BT-90 as part of BG-19.
      final IDType aCreditorRefID = aHeaderSettlement.getCreditorReferenceID ();
      if (aCreditorRefID != null)
      {
        final oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.IDType aSellerID = _copyID (aCreditorRefID);
        if (aSellerID != null)
        {
          aSellerID.setSchemeID (EN16931CodeLists.CREDITOR_REFERENCE_SCHEME_ID);
          aSellerIDHandler.accept (aSellerID);
        }
      }

      final FinancialAccountType aUBLFinancialAccount = new FinancialAccountType ();

      // BT-91
      final DebtorFinancialAccountType aAccount = aPaymentMeans.getPayerPartyDebtorFinancialAccount ();
      if (aAccount != null)
      {
        // BT-91 Debited account identifier. Since EN 16931:2026 CII allows ram:ProprietaryID as an
        // alternative to ram:IBANID, exactly like BT-84 on the creditor side.
        aUBLFinancialAccount.setID (_copyID (aAccount.getIBANID ()));
        if (aUBLFinancialAccount.getID () == null)
          aUBLFinancialAccount.setID (_copyID (aAccount.getProprietaryID ()));
        // BT-216 Debited account name - new in EN 16931:2026
        ifNotNull (copyName (aAccount.getAccountName (), new NameType ()), aUBLFinancialAccount::setName);
      }

      // BT-215 Debited account payment service provider identifier - new in EN 16931:2026
      final DebtorFinancialInstitutionType aInstitution = aPaymentMeans.getPayerSpecifiedDebtorFinancialInstitution ();
      if (aInstitution != null)
      {
        final BranchType aUBLBranch = new BranchType ();
        aUBLBranch.setID (_copyID (aInstitution.getBICID ()));
        if (aUBLBranch.getID () != null)
          aUBLFinancialAccount.setFinancialInstitutionBranch (aUBLBranch);
      }

      if (aUBLFinancialAccount.getID () != null || aUBLFinancialAccount.getFinancialInstitutionBranch () != null)
        aUBLPaymentMandate.setPayerFinancialAccount (aUBLFinancialAccount);

      aUBLPaymentMeans.setPaymentMandate (aUBLPaymentMandate);
    }

    if (bIsBG17 || bIsBG18 || bIsBG19 || isPaymentMeansCodeOtherKnown (sTypeCode))
      aPaymentMeansSuccessHandler.accept (aUBLPaymentMeans);
    else
      aErrorList.add (buildError (null,
                                  "Failed to determine a supported Payment Means Type from code '" + sTypeCode + "'"));
  }

  private static boolean _isInCurrency (@NonNull final TaxTotalType aUBLTaxTotal, @Nullable final String sCurrencyCode)
  {
    return sCurrencyCode != null &&
           aUBLTaxTotal.getTaxAmount () != null &&
           sCurrencyCode.equals (aUBLTaxTotal.getTaxAmount ().getCurrencyID ());
  }

  /**
   * BG-23 - find the tax total in the given currency. The fallback is checked first, so that a
   * document with BT-5 = BT-6 keeps all subtotals together.
   */
  @NonNull
  private static TaxTotalType _getTaxTotalInCurrency (@NonNull final List <TaxTotalType> aUBLTaxTotals,
                                                      @Nullable final String sCurrencyCode,
                                                      @NonNull final TaxTotalType aFallback)
  {
    if (_isInCurrency (aFallback, sCurrencyCode))
      return aFallback;
    for (final TaxTotalType aUBLTaxTotal : aUBLTaxTotals)
      if (_isInCurrency (aUBLTaxTotal, sCurrencyCode))
        return aUBLTaxTotal;
    return aFallback;
  }

  @Nullable
  private OrderReferenceType _createUBLOrderRef (@Nullable final ReferencedDocumentType aBuyerOrderRef,
                                                 @Nullable final ReferencedDocumentType aSellerOrderRef)
  {
    final OrderReferenceType aUBLOrderRef = new OrderReferenceType ();
    if (aBuyerOrderRef != null)
      aUBLOrderRef.setID (aBuyerOrderRef.getIssuerAssignedIDValue ());

    if (aSellerOrderRef != null)
    {
      if (aUBLOrderRef.getIDValue () == null)
      {
        // Mandatory element
        aUBLOrderRef.setID (getDefaultOrderRefID ());
      }
      ifNotEmpty (aSellerOrderRef.getIssuerAssignedIDValue (), aUBLOrderRef::setSalesOrderID);
    }

    // Ignore defacto empty elements
    if (StringHelper.isEmpty (aUBLOrderRef.getIDValue ()) &&
        StringHelper.isEmpty (aUBLOrderRef.getSalesOrderIDValue ()))
      return null;

    return aUBLOrderRef;
  }

  /**
   * BT-122-1 Supporting document reference code and BT-122-1-1 its list identifier. Both are new in
   * EN 16931:2026, which requires cbc:DocumentTypeCode="916" on BG-24. The EN 16931:2017 binding
   * had no such element, which is why EN16931CodeLists.isValidDocumentReferenceTypeCode does not
   * accept "916".
   *
   * @param aRD
   *        The CII source document reference. May not be <code>null</code>.
   * @param aUBLDocRef
   *        The UBL document reference to complete. May not be <code>null</code>.
   */
  private static void _applySupportingDocumentTypeCode (@NonNull final ReferencedDocumentType aRD,
                                                        @NonNull final DocumentReferenceType aUBLDocRef)
  {
    if (EN16931CodeLists.DOCUMENT_TYPE_CODE_SUPPORTING_DOCUMENT.equals (aRD.getTypeCodeValue ()))
    {
      final DocumentTypeCodeType aUBLTypeCode = new DocumentTypeCodeType ();
      aUBLTypeCode.setValue (EN16931CodeLists.DOCUMENT_TYPE_CODE_SUPPORTING_DOCUMENT);
      // BT-122-1-1
      aUBLTypeCode.setListID (EN16931CodeLists.DOCUMENT_TYPE_CODE_LIST_ID);
      aUBLDocRef.setDocumentTypeCode (aUBLTypeCode);
    }
  }

  @Nullable
  private static DocumentReferenceType _toDocumentReference (@Nullable final String sID)
  {
    if (StringHelper.isEmpty (sID))
      return null;

    final DocumentReferenceType ret = new DocumentReferenceType ();
    ret.setID (sID);
    return ret;
  }

  // BT-189/BT-190, BT-191/BT-192: a UBL LineReference with a mandatory cbc:LineID plus the
  // referenced document identifier
  @Nullable
  private static LineReferenceType _toLineReference (@Nullable final ReferencedDocumentType aRD)
  {
    if (aRD == null)
      return null;

    final String sLineID = aRD.getLineIDValue ();
    final DocumentReferenceType aUBLDocRef = _toDocumentReference (aRD.getIssuerAssignedIDValue ());
    if (StringHelper.isEmpty (sLineID) && aUBLDocRef == null)
      return null;

    final LineReferenceType ret = new LineReferenceType ();
    // cbc:LineID is mandatory in UBL, so a reference that has only the document identifier still
    // needs the placeholder the binding prescribes for it
    ret.setLineID (StringHelper.isNotEmpty (sLineID) ? sLineID : EN16931CodeLists.MISSING_VALUE_PLACEHOLDER);
    ret.setDocumentReference (aUBLDocRef);
    return ret;
  }

  // BG-35 EARLY PAYMENT DISCOUNT (BT-170/BT-170-1/BT-171/BT-172) - new in EN 16931:2026
  @Nullable
  private static PaymentTermsType _convertEarlyPaymentDiscount (@Nullable final TradePaymentDiscountTermsType aDiscount,
                                                                @Nullable final String sDefaultCurrencyCode,
                                                                @NonNull final IErrorList aErrorList)
  {
    if (aDiscount == null)
      return null;

    final PaymentTermsType aUBLPaymentTerms = new PaymentTermsType ();

    // BT-170 Discount end date
    if (aDiscount.getBasisDateTime () != null)
    {
      final LocalDate aEndDate = parseDate (aDiscount.getBasisDateTime ().getDateTimeString (), aErrorList);
      if (aEndDate != null)
      {
        final PeriodType aUBLPeriod = new PeriodType ();
        aUBLPeriod.setEndDate (aEndDate);
        aUBLPaymentTerms.setSettlementPeriod (aUBLPeriod);
      }
    }

    // BT-171 Discount percentage
    ifNotNull (aDiscount.getCalculationPercentValue (), aUBLPaymentTerms::setSettlementDiscountPercent);

    // BT-172 Discount amount
    ifNotNull (copyAmount (aDiscount.getActualDiscountAmount (),
                           new oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.SettlementDiscountAmountType (),
                           sDefaultCurrencyCode), aUBLPaymentTerms::setSettlementDiscountAmount);

    if (aUBLPaymentTerms.getSettlementPeriod () == null &&
        aUBLPaymentTerms.getSettlementDiscountPercent () == null &&
        aUBLPaymentTerms.getSettlementDiscountAmount () == null)
      return null;

    return aUBLPaymentTerms;
  }

  // BG-36 LATE PAYMENT PENALTY (BT-181/BT-181-1/BT-182/BT-183) - new in EN 16931:2026
  @Nullable
  private static PaymentTermsType _convertLatePaymentPenalty (@Nullable final TradePaymentPenaltyTermsType aPenalty,
                                                              @Nullable final String sDefaultCurrencyCode,
                                                              @NonNull final IErrorList aErrorList)
  {
    if (aPenalty == null)
      return null;

    final PaymentTermsType aUBLPaymentTerms = new PaymentTermsType ();

    // BT-181 Penalty start date
    if (aPenalty.getBasisDateTime () != null)
    {
      final LocalDate aStartDate = parseDate (aPenalty.getBasisDateTime ().getDateTimeString (), aErrorList);
      if (aStartDate != null)
      {
        final PeriodType aUBLPeriod = new PeriodType ();
        aUBLPeriod.setStartDate (aStartDate);
        aUBLPaymentTerms.setPenaltyPeriod (aUBLPeriod);
      }
    }

    // BT-182 Penalty yearly interest percentage
    if (aPenalty.getCalculationPercentValue () != null)
    {
      final InterestRateType aUBLInterestRate = new InterestRateType ();
      aUBLInterestRate.setInterestRatePercent (aPenalty.getCalculationPercentValue ());
      aUBLPaymentTerms.setPenaltyInterestRate (aUBLInterestRate);
    }

    // BT-183 Penalty amount
    ifNotNull (copyAmount (aPenalty.getActualPenaltyAmount (),
                           new oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.PenaltyAmountType (),
                           sDefaultCurrencyCode), aUBLPaymentTerms::setPenaltyAmount);

    if (aUBLPaymentTerms.getPenaltyPeriod () == null &&
        aUBLPaymentTerms.getPenaltyInterestRate () == null &&
        aUBLPaymentTerms.getPenaltyAmount () == null)
      return null;

    return aUBLPaymentTerms;
  }

  @Nullable
  public InvoiceType convertToInvoice (@NonNull final CrossIndustryInvoiceType aCIIInvoice,
                                       @NonNull final ErrorList aErrorList)
  {
    ValueEnforcer.notNull (aCIIInvoice, "CIIInvoice");
    ValueEnforcer.notNull (aErrorList, "ErrorList");

    final ExchangedDocumentType aED = aCIIInvoice.getExchangedDocument ();
    final SupplyChainTradeTransactionType aSCTT = aCIIInvoice.getSupplyChainTradeTransaction ();
    if (aSCTT == null)
    {
      // Mandatory element
      return null;
    }

    final HeaderTradeAgreementType aHeaderAgreement = aSCTT.getApplicableHeaderTradeAgreement ();
    final HeaderTradeDeliveryType aHeaderDelivery = aSCTT.getApplicableHeaderTradeDelivery ();
    final HeaderTradeSettlementType aHeaderSettlement = aSCTT.getApplicableHeaderTradeSettlement ();
    if (aHeaderAgreement == null || aHeaderDelivery == null || aHeaderSettlement == null)
    {
      // All mandatory elements
      return null;
    }

    final InvoiceType aUBLInvoice = new InvoiceType ();
    if (false)
      aUBLInvoice.setUBLVersionID (UBL_VERSION);

    final ExchangedDocumentContextType aEDC = aCIIInvoice.getExchangedDocumentContext ();
    if (aEDC != null)
    {
      if (aEDC.hasBusinessProcessSpecifiedDocumentContextParameterEntries ())
      {
        // BT-23
        aUBLInvoice.setProfileID (aEDC.getBusinessProcessSpecifiedDocumentContextParameterAtIndex (0).getIDValue ());
      }
      if (aEDC.hasGuidelineSpecifiedDocumentContextParameterEntries ())
      {
        // BT-24
        aUBLInvoice.setCustomizationID (aEDC.getGuidelineSpecifiedDocumentContextParameterAtIndex (0).getIDValue ());
      }
    }

    // Overwrite with custom values, if provided
    if (StringHelper.isNotEmpty (getProfileID ()))
      aUBLInvoice.setProfileID (getProfileID ());
    if (StringHelper.isNotEmpty (getCustomizationID ()))
      aUBLInvoice.setCustomizationID (getCustomizationID ());

    // BT-1 Invoice number
    if (aED != null)
      aUBLInvoice.setID (aED.getIDValue ());

    // Mandatory supplier
    final SupplierPartyType aUBLSupplier = new SupplierPartyType ();
    aUBLInvoice.setAccountingSupplierParty (aUBLSupplier);

    // Mandatory customer
    final CustomerPartyType aUBLCustomer = new CustomerPartyType ();
    aUBLInvoice.setAccountingCustomerParty (aUBLCustomer);

    // BT-2 Invoice issue date + BT-166 Invoice issue time
    // CII represents both with a single element; @format "102" is date only (BT-2-1) and
    // @format "208" is date and time (BT-166-1).
    {
      final un.unece.uncefact.data.standard.cii.d25a.udt.DateTimeType.DateTimeString aDTS = aED == null ||
                                                                                            aED.getIssueDateTime () == null ? null
                                                                                                                            : aED.getIssueDateTime ()
                                                                                                                                 .getDateTimeString ();
      if (aDTS != null)
      {
        final EEN16931DateFormatCode eFormat = EEN16931DateFormatCode.getFromIDOrDefault (aDTS.getFormat ());
        if (eFormat != null && eFormat.hasTime ())
        {
          final XMLOffsetDateTime aIssueDateTime = parseDateTime (aDTS.getValue (), aDTS.getFormat (), aErrorList);
          if (aIssueDateTime != null)
          {
            aUBLInvoice.setIssueDate (aIssueDateTime.toLocalDate ());
            // BT-166
            aUBLInvoice.setIssueTime (aIssueDateTime.toXMLOffsetTime ());
          }
        }
        else
        {
          final LocalDate aIssueDate = parseDate (aDTS, aErrorList);
          if (aIssueDate != null)
            aUBLInvoice.setIssueDate (aIssueDate);
        }
      }
    }

    // BT-9 Payment due date
    {
      LocalDate aDueDate = null;
      for (final TradePaymentTermsType aPaymentTerms : aHeaderSettlement.getSpecifiedTradePaymentTerms ())
        if (aPaymentTerms.getDueDateDateTime () != null)
        {
          aDueDate = parseDate (aPaymentTerms.getDueDateDateTime ().getDateTimeString (), aErrorList);
          if (aDueDate != null)
            break;
        }
      if (aDueDate != null)
        aUBLInvoice.setDueDate (aDueDate);
    }

    // BT-3 Invoice type code
    if (aED != null)
      aUBLInvoice.setInvoiceTypeCode (aED.getTypeCodeValue ());

    // BG-1 INVOICE NOTE (BT-21/BT-22)
    if (aED != null)
      for (final un.unece.uncefact.data.standard.cii.d25a.rabie.NoteType aEDNote : aED.getIncludedNote ())
        ifNotNull (_copyAnnotation (aEDNote), aUBLInvoice::addAnnotation);

    // BT-7 Value added tax point date
    for (final TradeTaxType aTradeTax : aHeaderSettlement.getApplicableTradeTax ())
    {
      if (aTradeTax.getTaxPointDate () != null)
      {
        final LocalDate aTaxPointDate = parseDate (aTradeTax.getTaxPointDate ().getDateString (), aErrorList);
        if (aTaxPointDate != null)
        {
          // Use the first tax point date only
          aUBLInvoice.setTaxPointDate (aTaxPointDate);
          break;
        }
      }
    }

    // BT-5 Invoice currency code
    final String sDefaultCurrencyCode = aHeaderSettlement.getInvoiceCurrencyCodeValue ();
    aUBLInvoice.setDocumentCurrencyCode (sDefaultCurrencyCode);

    // BT-167 VAT accounting currency exchange rate + BT-167-1 target and BT-167-2 source currency
    // New in EN 16931:2026
    {
      final TradeCurrencyExchangeType aExchange = aHeaderSettlement.getInvoiceApplicableTradeCurrencyExchange ();
      if (aExchange != null && aExchange.getConversionRateValue () != null)
      {
        final ExchangeRateType aUBLExchangeRate = new ExchangeRateType ();
        aUBLExchangeRate.setCalculationRate (aExchange.getConversionRateValue ());
        // BT-167-1
        ifNotEmpty (aExchange.getTargetCurrencyCodeValue (), aUBLExchangeRate::setTargetCurrencyCode);
        // BT-167-2
        ifNotEmpty (aExchange.getSourceCurrencyCodeValue (), aUBLExchangeRate::setSourceCurrencyCode);
        aUBLInvoice.setTaxExchangeRate (aUBLExchangeRate);
      }
    }

    // BT-6 VAT accounting currency code
    if (aHeaderSettlement.getTaxCurrencyCodeValue () != null)
    {
      aUBLInvoice.setTaxCurrencyCode (aHeaderSettlement.getTaxCurrencyCodeValue ());
    }

    // BT-19 Buyer accounting reference
    for (final TradeAccountingAccountType aAccount : aHeaderSettlement.getReceivableSpecifiedTradeAccountingAccount ())
    {
      final String sID = aAccount.getIDValue ();
      if (StringHelper.isNotEmpty (sID))
      {
        // Use the first ID
        aUBLInvoice.setAccountingCost (sID);
        break;
      }
    }

    // BT-10 Buyer reference + BT-10-1 Scheme identifier
    // Since UBL 2.5 / CII D25A this is the 0..n cac:BuyerAssignedReference element
    for (final IDType aCIIBuyerRef : aHeaderAgreement.getBuyerReferenceID ())
      if (StringHelper.isNotEmpty (aCIIBuyerRef.getValue ()))
      {
        final BuyerAssignedReferenceType aUBLBuyerRef = new BuyerAssignedReferenceType ();
        aUBLBuyerRef.addBuyerReference (new BuyerReferenceType (aCIIBuyerRef.getValue ()));
        // BT-10-1
        ifNotEmpty (aCIIBuyerRef.getSchemeID (), aUBLBuyerRef::setBuyerReferenceCode);
        aUBLInvoice.addBuyerAssignedReference (aUBLBuyerRef);
      }

    // BG-14 INVOICING PERIOD (BT-73/BT-74)
    {
      final PeriodType aUBLPeriod = new PeriodType ();
      final SpecifiedPeriodType aSPT = aHeaderSettlement.getBillingSpecifiedPeriod ();
      if (aSPT != null)
      {
        final DateTimeType aStartDT = aSPT.getStartDateTime ();
        if (aStartDT != null)
          aUBLPeriod.setStartDate (parseDate (aStartDT.getDateTimeString (), aErrorList));

        final DateTimeType aEndDT = aSPT.getEndDateTime ();
        if (aEndDT != null)
          aUBLPeriod.setEndDate (parseDate (aEndDT.getDateTimeString (), aErrorList));
      }

      // BT-8 Value added tax point date code
      if (aHeaderSettlement.hasApplicableTradeTaxEntries ())
      {
        final TradeTaxType aTradeTax = aHeaderSettlement.getApplicableTradeTaxAtIndex (0);
        if (StringHelper.isNotEmpty (aTradeTax.getDueDateTypeCodeValue ()))
          aUBLPeriod.addDescriptionCode (new DescriptionCodeType (EN16931CodeLists.mapDueDateTypeCodeCIIToUBL (aTradeTax.getDueDateTypeCodeValue ())));
      }

      if (aUBLPeriod.getStartDate () != null ||
          aUBLPeriod.getEndDate () != null ||
          aUBLPeriod.hasDescriptionCodeEntries ())
        aUBLInvoice.addInvoicePeriod (aUBLPeriod);
    }

    // BT-13 Purchase order reference + BT-14 Sales order reference
    {
      final OrderReferenceType aUBLOrderRef = _createUBLOrderRef (aHeaderAgreement.getBuyerOrderReferencedDocument (),
                                                                  aHeaderAgreement.getSellerOrderReferencedDocument ());
      aUBLInvoice.setOrderReference (aUBLOrderRef);
    }

    // BG-3 PRECEDING INVOICE REFERENCE (BT-25/BT-26)
    {
      // CII D25A: InvoiceReferencedDocument is a 0..n element, matching BG-3
      for (final ReferencedDocumentType aRD : aHeaderSettlement.getInvoiceReferencedDocument ())
      {
        final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aRD, aErrorList);
        if (aUBLDocRef != null)
        {
          // BT-202 Preceding invoice type code - new in EN 16931:2026
          ifNotEmpty (aRD.getTypeCodeValue (), aUBLDocRef::setDocumentTypeCode);

          final BillingReferenceType aUBLBillingRef = new BillingReferenceType ();
          aUBLBillingRef.setInvoiceDocumentReference (aUBLDocRef);
          aUBLInvoice.addBillingReference (aUBLBillingRef);
        }
      }
    }

    // BT-16 Despatch advice reference
    {
      final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aHeaderDelivery.getDespatchAdviceReferencedDocument (),
                                                                          aErrorList);
      if (aUBLDocRef != null)
        aUBLInvoice.addDespatchDocumentReference (aUBLDocRef);
    }

    // BT-15 Receiving advice reference
    {
      final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aHeaderDelivery.getReceivingAdviceReferencedDocument (),
                                                                          aErrorList);
      if (aUBLDocRef != null)
        aUBLInvoice.addReceiptDocumentReference (aUBLDocRef);
    }

    // BT-197 Delivery note reference - new in EN 16931:2026
    {
      final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aHeaderDelivery.getDeliveryNoteReferencedDocument (),
                                                                          aErrorList);
      if (aUBLDocRef != null)
        aUBLInvoice.addDeliveryNoteDocumentReference (aUBLDocRef);
    }

    // BT-17 Tender or lot reference (OriginatorDocumentReference)
    {
      for (final ReferencedDocumentType aRD : aHeaderAgreement.getAdditionalReferencedDocument ())
      {
        // Use for "Tender or lot reference" with TypeCode "50" (BT-17)
        if (EN16931CodeLists.isOriginatorDocumentReferenceTypeCode (aRD.getTypeCodeValue ()))
        {
          final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aRD, aErrorList);
          if (aUBLDocRef != null)
          {
            // Explicitly disallowed here
            aUBLDocRef.setDocumentTypeCode ((DocumentTypeCodeType) null);
            aUBLInvoice.addOriginatorDocumentReference (aUBLDocRef);
          }
        }
      }
    }

    // BT-12 Contract reference
    {
      final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aHeaderAgreement.getContractReferencedDocument (),
                                                                          aErrorList);
      if (aUBLDocRef != null)
        aUBLInvoice.addContractDocumentReference (aUBLDocRef);
    }

    // BG-24 ADDITIONAL SUPPORTING DOCUMENTS + BT-18/BT-18-1/BT-18-2 Invoiced object identifier
    {
      for (final ReferencedDocumentType aRD : aHeaderAgreement.getAdditionalReferencedDocument ())
      {
        // Except OriginatorDocumentReference (BT-17/BT-17-1)
        if (!EN16931CodeLists.isOriginatorDocumentReferenceTypeCode (aRD.getTypeCodeValue ()))
        {
          final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aRD, aErrorList);
          if (aUBLDocRef != null)
          {
            _applySupportingDocumentTypeCode (aRD, aUBLDocRef);
            aUBLInvoice.addAdditionalDocumentReference (aUBLDocRef);
          }
        }
      }
    }

    // BT-11 Project reference
    {
      final ProcuringProjectType aSpecifiedProcuring = aHeaderAgreement.getSpecifiedProcuringProject ();
      if (aSpecifiedProcuring != null)
      {
        final String sID = aSpecifiedProcuring.getIDValue ();
        if (StringHelper.isNotEmpty (sID))
        {
          final ProjectReferenceType aUBLProjectRef = new ProjectReferenceType ();
          aUBLProjectRef.setID (sID);
          aUBLInvoice.addProjectReference (aUBLProjectRef);
        }
      }
    }

    // BG-4 SELLER
    {
      final TradePartyType aSellerParty = aHeaderAgreement.getSellerTradeParty ();
      if (aSellerParty != null)
      {
        // BT-27
        final PartyType aUBLParty = _convertParty (aSellerParty, true, true);

        for (final TaxRegistrationType aTaxRegistration : aSellerParty.getSpecifiedTaxRegistration ())
        {
          final PartyTaxSchemeType aUBLPartyTaxScheme = _convertPartyTaxScheme (aTaxRegistration);
          if (aUBLPartyTaxScheme != null)
            aUBLParty.addPartyTaxScheme (aUBLPartyTaxScheme);
        }

        _convertPartyLegalEntity (aSellerParty, aUBLParty);

        final ContactType aUBLContact = _convertContact (aSellerParty);
        if (aUBLContact != null)
          aUBLParty.setContact (aUBLContact);

        aUBLSupplier.setParty (aUBLParty);
      }
    }

    // BG-7 BUYER
    {
      final TradePartyType aBuyerParty = aHeaderAgreement.getBuyerTradeParty ();
      if (aBuyerParty != null)
      {
        // BT-44 Buyer name
        final PartyType aUBLParty = _convertParty (aBuyerParty, false, true);

        // BT-48 Buyer VAT identifier
        for (final TaxRegistrationType aTaxRegistration : aBuyerParty.getSpecifiedTaxRegistration ())
        {
          final PartyTaxSchemeType aUBLPartyTaxScheme = _convertPartyTaxScheme (aTaxRegistration);
          if (aUBLPartyTaxScheme != null)
            aUBLParty.addPartyTaxScheme (aUBLPartyTaxScheme);
        }

        // BT-45/BT-47/BT-47-1 Buyer legal entity
        _convertPartyLegalEntity (aBuyerParty, aUBLParty);

        // BG-9 BUYER CONTACT (BT-56/BT-57/BT-58)
        final ContactType aUBLContact = _convertContact (aBuyerParty);
        if (aUBLContact != null)
          aUBLParty.setContact (aUBLContact);

        aUBLCustomer.setParty (aUBLParty);
      }
    }

    // BG-10 PAYEE
    {
      final TradePartyType aPayeeParty = aHeaderSettlement.getPayeeTradeParty ();
      if (aPayeeParty != null)
      {
        // BT-59 Payee name
        final PartyType aUBLParty = _convertParty (aPayeeParty, false, false);

        for (final TaxRegistrationType aTaxRegistration : aPayeeParty.getSpecifiedTaxRegistration ())
        {
          final PartyTaxSchemeType aUBLPartyTaxScheme = _convertPartyTaxScheme (aTaxRegistration);
          if (aUBLPartyTaxScheme != null)
            aUBLParty.addPartyTaxScheme (aUBLPartyTaxScheme);
        }

        // BT-61/BT-61-1 Payee legal registration identifier
        _convertPartyLegalEntity (aPayeeParty, aUBLParty);

        final ContactType aUBLContact = _convertContact (aPayeeParty);
        if (aUBLContact != null)
          aUBLParty.setContact (aUBLContact);

        aUBLInvoice.setPayeeParty (aUBLParty);
      }
    }

    // BG-11 SELLER TAX REPRESENTATIVE PARTY
    {
      final TradePartyType aTaxRepresentativeParty = aHeaderAgreement.getSellerTaxRepresentativeTradeParty ();
      if (aTaxRepresentativeParty != null)
      {
        // BT-62 Seller tax representative name
        final PartyType aUBLParty = _convertParty (aTaxRepresentativeParty, false, false);

        // BT-63 Seller tax representative VAT identifier
        for (final TaxRegistrationType aTaxRegistration : aTaxRepresentativeParty.getSpecifiedTaxRegistration ())
        {
          final PartyTaxSchemeType aUBLPartyTaxScheme = _convertPartyTaxScheme (aTaxRegistration);
          if (aUBLPartyTaxScheme != null)
            aUBLParty.addPartyTaxScheme (aUBLPartyTaxScheme);
        }

        final ContactType aUBLContact = _convertContact (aTaxRepresentativeParty);
        if (aUBLContact != null)
          aUBLParty.setContact (aUBLContact);

        aUBLInvoice.setTaxRepresentativeParty (aUBLParty);
      }
    }

    // BG-13 DELIVERY INFORMATION
    {
      final DeliveryType aUBLDelivery = new DeliveryType ();
      boolean bUseDelivery = false;

      // BT-72 Actual delivery date
      final SupplyChainEventType aSCE = aHeaderDelivery.getActualDeliverySupplyChainEvent ();
      if (aSCE != null)
      {
        final DateTimeType aODT = aSCE.getOccurrenceDateTime ();
        if (aODT != null)
        {
          aUBLDelivery.setActualDeliveryDate (parseDate (aODT.getDateTimeString (), aErrorList));
          bUseDelivery = true;
        }
      }

      final TradePartyType aShipToParty = aHeaderDelivery.getShipToTradeParty ();
      if (aShipToParty != null)
      {
        final oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_25.LocationType aUBLDeliveryLocation = new oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_25.LocationType ();
        boolean bUseLocation = false;

        // BT-71/BT-71-1 Deliver to location identifier
        final oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.IDType aUBLID = _extractFirstPartyID (aShipToParty);
        if (aUBLID != null)
        {
          aUBLDeliveryLocation.setID (aUBLID);
          bUseLocation = true;
        }

        // BG-15 DELIVER TO ADDRESS (BT-75 to BT-80, BT-165)
        final TradeAddressType aPostalAddress = aShipToParty.getPostalTradeAddress ();
        if (aPostalAddress != null)
        {
          aUBLDeliveryLocation.setAddress (_convertPostalAddress (aPostalAddress));
          bUseLocation = true;
        }

        if (bUseLocation)
        {
          aUBLDelivery.setDeliveryLocation (aUBLDeliveryLocation);
          bUseDelivery = true;
        }

        // BT-70 Deliver to party name
        final TextType aName = aShipToParty.getName ();
        if (aName != null && StringHelper.isNotEmpty (aName.getValue ()))
        {
          final PartyType aUBLDeliveryParty = new PartyType ();
          final PartyNameType aUBLPartyName = new PartyNameType ();
          aUBLPartyName.setName (copyName (aName, new NameType ()));
          aUBLDeliveryParty.addPartyName (aUBLPartyName);
          aUBLDelivery.setDeliveryParty (aUBLDeliveryParty);
          bUseDelivery = true;
        }
      }

      if (bUseDelivery)
        aUBLInvoice.addDelivery (aUBLDelivery);
    }

    // BG-16 PAYMENT INSTRUCTIONS
    {
      for (final TradeSettlementPaymentMeansType aPaymentMeans : aHeaderSettlement.getSpecifiedTradeSettlementPaymentMeans ())
      {
        _convertPaymentMeans (aHeaderSettlement,
                              aPaymentMeans,
                              // BT-90: place on Payee if present, otherwise on Seller
                              x -> {
                                if (aUBLInvoice.getPayeeParty () != null)
                                  _addPartyID (x, aUBLInvoice.getPayeeParty ());
                                else
                                  _addPartyID (x, aUBLInvoice.getAccountingSupplierParty ().getParty ());
                              },
                              aUBLInvoice::addPaymentMeans,
                              aErrorList);

        // Allowed again in 1.2.1: exactly 2
        if (false)
          // Since v1.2.0 only one is allowed
          if (true)
            break;
      }
    }

    // BG-34 CHARGES ON BEHALF OF A THIRD PARTY (BT-179/BT-179-1/BT-180) - new in EN 16931:2026
    // CII holds these in ram:SpecifiedFinancialAdjustment, UBL in cac:CollectionInvoiceLine
    {
      int nAdjustmentIndex = 0;
      for (final FinancialAdjustmentType aAdjustment : aHeaderSettlement.getSpecifiedFinancialAdjustment ())
      {
        nAdjustmentIndex++;
        final InvoiceLineType aUBLCollectionLine = new InvoiceLineType ();

        // BT-179-1 Line identifier. Mandatory in UBL but CII has no counterpart, so a 1 based
        // sequence number is used.
        aUBLCollectionLine.setID (Integer.toString (nAdjustmentIndex));

        // BT-179 Charge amount collected on behalf of a third party
        // CII D25A: ActualAmount is a 0..n element
        if (aAdjustment.hasActualAmountEntries ())
          ifNotNull (copyAmount (aAdjustment.getActualAmountAtIndex (0),
                                 new oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.TaxInclusiveLineExtensionAmountType (),
                                 sDefaultCurrencyCode), aUBLCollectionLine::setTaxInclusiveLineExtensionAmount);

        // BT-180 Charges specification. cac:Item is mandatory in UBL.
        final ItemType aUBLItem = new ItemType ();
        for (final TextType aReason : aAdjustment.getReason ())
          ifNotNull (copyName (aReason, new DescriptionType ()), aUBLItem::addDescription);
        aUBLCollectionLine.setItem (aUBLItem);

        aUBLInvoice.addCollectionInvoiceLine (aUBLCollectionLine);
      }
    }

    // BG-33 PAYMENT TERMS (BT-20) + BG-35 EARLY PAYMENT DISCOUNT + BG-36 LATE PAYMENT PENALTY
    // All three groups share cac:PaymentTerms in UBL, but CII keeps them in separate containers.
    // One cac:PaymentTerms is emitted per CII container so that they stay distinguishable.
    {
      for (final TradePaymentTermsType aPaymentTerms : aHeaderSettlement.getSpecifiedTradePaymentTerms ())
      {
        // BG-33 - BT-20 Payment term text
        final PaymentTermsType aUBLPaymenTerms = new PaymentTermsType ();

        for (final TextType aDesc : aPaymentTerms.getDescription ())
          ifNotNull (_copyNote (aDesc), aUBLPaymenTerms::addNote);

        if (aUBLPaymenTerms.hasNoteEntries ())
          aUBLInvoice.addPaymentTerms (aUBLPaymenTerms);

        // BG-35 EARLY PAYMENT DISCOUNT
        ifNotNull (_convertEarlyPaymentDiscount (aPaymentTerms.getApplicableTradePaymentDiscountTerms (),
                                                 sDefaultCurrencyCode,
                                                 aErrorList), aUBLInvoice::addPaymentTerms);

        // BG-36 LATE PAYMENT PENALTY
        ifNotNull (_convertLatePaymentPenalty (aPaymentTerms.getApplicableTradePaymentPenaltyTerms (),
                                               sDefaultCurrencyCode,
                                               aErrorList), aUBLInvoice::addPaymentTerms);
      }
    }

    // BG-20 DOCUMENT LEVEL ALLOWANCES / BG-21 DOCUMENT LEVEL CHARGES
    {
      for (final TradeAllowanceChargeType aAllowanceCharge : aHeaderSettlement.getSpecifiedTradeAllowanceCharge ())
      {
        ETriState eIsCharge = ETriState.UNDEFINED;
        if (aAllowanceCharge.getChargeIndicator () != null)
          eIsCharge = parseIndicator (aAllowanceCharge.getChargeIndicator (), aErrorList);
        else
          aErrorList.add (buildError (new String [] { "CrossIndustryInvoice",
                                                      "SupplyChainTradeTransaction",
                                                      "ApplicableHeaderTradeSettlement",
                                                      "SpecifiedTradeAllowanceCharge" },
                                      "Failed to determine if SpecifiedTradeAllowanceCharge is an Allowance or a Charge"));
        if (eIsCharge.isDefined ())
        {
          final AllowanceChargeType aUBLAllowanceCharge = new AllowanceChargeType ();
          aUBLAllowanceCharge.setChargeIndicator (eIsCharge.getAsBooleanValue ());
          _copyAllowanceCharge (aAllowanceCharge, aUBLAllowanceCharge, sDefaultCurrencyCode);
          aUBLInvoice.addAllowanceCharge (aUBLAllowanceCharge);
        }
      }
    }

    final TradeSettlementHeaderMonetarySummationType aSTSHMS = aHeaderSettlement.getSpecifiedTradeSettlementHeaderMonetarySummation ();

    // BG-23 VAT BREAKDOWN + BT-110/BT-111 Tax totals
    {
      TaxTotalType aUBLTaxTotal = null;
      if (aSTSHMS != null && aSTSHMS.hasTaxTotalAmountEntries ())
      {
        // BT-110/BT-110-1 Invoice total VAT amount and its currency, respectively
        // BT-111/BT-111-1 the same in the VAT accounting currency
        for (final AmountType aTaxTotalAmount : aSTSHMS.getTaxTotalAmount ())
        {
          final TaxTotalType aUBLCurTaxTotal = new TaxTotalType ();
          aUBLCurTaxTotal.setTaxAmount (copyAmount (aTaxTotalAmount, new TaxAmountType (), sDefaultCurrencyCode));
          aUBLInvoice.addTaxTotal (aUBLCurTaxTotal);

          // The VAT breakdown belongs to BT-110, which is in the document currency (BT-5). CII does not
          // define the order of BT-110 and BT-111. Fall back to the first one.
          if (aUBLTaxTotal == null ||
              (!_isInCurrency (aUBLTaxTotal, sDefaultCurrencyCode) &&
               _isInCurrency (aUBLCurTaxTotal, sDefaultCurrencyCode)))
          {
            aUBLTaxTotal = aUBLCurTaxTotal;
          }
        }
      }
      else
      {
        // Mandatory in UBL
        final TaxAmountType aUBLTaxAmount = new TaxAmountType ();
        aUBLTaxAmount.setValue (BigDecimal.ZERO);
        aUBLTaxAmount.setCurrencyID (sDefaultCurrencyCode);

        aUBLTaxTotal = new TaxTotalType ();
        aUBLTaxTotal.setTaxAmount (aUBLTaxAmount);
        aUBLInvoice.addTaxTotal (aUBLTaxTotal);
      }

      // BG-23 VAT BREAKDOWN subtotals
      for (final TradeTaxType aTradeTax : aHeaderSettlement.getApplicableTradeTax ())
      {
        final TaxSubtotalType aUBLTaxSubtotal = new TaxSubtotalType ();

        // BT-184 VAT breakdown currency - new in EN 16931:2026. If present it takes precedence
        // over the invoice currency for this breakdown.
        final String sBreakdownCurrency = StringHelper.getNotEmpty (aTradeTax.getCurrencyCodeValue (),
                                                                    sDefaultCurrencyCode);

        // BT-116 VAT category taxable amount + BT-116-1 its currency
        if (aTradeTax.hasBasisAmountEntries ())
        {
          aUBLTaxSubtotal.setTaxableAmount (copyAmount (aTradeTax.getBasisAmountAtIndex (0),
                                                        new TaxableAmountType (),
                                                        sBreakdownCurrency));
        }

        // BT-117 VAT category tax amount
        if (aTradeTax.hasCalculatedAmountEntries ())
        {
          aUBLTaxSubtotal.setTaxAmount (copyAmount (aTradeTax.getCalculatedAmountAtIndex (0),
                                                    new TaxAmountType (),
                                                    sBreakdownCurrency));
        }

        final TaxCategoryType aUBLTaxCategory = new TaxCategoryType ();
        // BT-118 VAT category code + BT-118-1 the fixed VAT tax type code
        aUBLTaxCategory.setID (aTradeTax.getCategoryCodeValue ());
        // BT-119 VAT category rate
        if (aTradeTax.getRateApplicablePercentValue () != null)
          aUBLTaxCategory.setPercent (BigHelper.getWithoutTrailingZeroes (aTradeTax.getRateApplicablePercentValue ()));
        // BT-121 VAT exemption reason code
        if (StringHelper.isNotEmpty (aTradeTax.getExemptionReasonCodeValue ()))
          aUBLTaxCategory.setTaxExemptionReasonCode (aTradeTax.getExemptionReasonCodeValue ());
        // BT-120 VAT exemption reason text
        if (aTradeTax.getExemptionReason () != null)
        {
          final TaxExemptionReasonType aUBLTaxExemptionReason = new TaxExemptionReasonType ();
          aUBLTaxExemptionReason.setValue (aTradeTax.getExemptionReason ().getValue ());
          aUBLTaxExemptionReason.setLanguageID (aTradeTax.getExemptionReason ().getLanguageID ());
          aUBLTaxExemptionReason.setLanguageLocaleID (aTradeTax.getExemptionReason ().getLanguageLocaleID ());
          aUBLTaxCategory.addTaxExemptionReason (aUBLTaxExemptionReason);
        }
        // BT-210 VAT breakdown goods/services code - new in EN 16931:2026
        ifNotEmpty (aTradeTax.getSupplyTypeCodeValue (), aUBLTaxCategory::setSupplyTypeCode);

        final TaxSchemeType aUBLTaxScheme = new TaxSchemeType ();
        aUBLTaxScheme.setID (getVATScheme ());
        aUBLTaxCategory.setTaxScheme (aUBLTaxScheme);
        aUBLTaxSubtotal.setTaxCategory (aUBLTaxCategory);

        // BG-23 may be repeated for the VAT accounting currency (BT-6). Each occurrence belongs to the
        // tax total in its own currency, so that BR-CO-14 holds for BT-110 and BT-111 alike.
        _getTaxTotalInCurrency (aUBLInvoice.getTaxTotal (), sBreakdownCurrency, aUBLTaxTotal).addTaxSubtotal (aUBLTaxSubtotal);
      }
    }

    // BG-22 DOCUMENT TOTALS
    {
      final MonetaryTotalType aUBLMonetaryTotal = new MonetaryTotalType ();
      if (aSTSHMS != null)
      {
        // BT-106 Sum of Invoice line net amount
        if (aSTSHMS.hasLineTotalAmountEntries ())
          aUBLMonetaryTotal.setLineExtensionAmount (copyAmount (aSTSHMS.getLineTotalAmountAtIndex (0),
                                                                new LineExtensionAmountType (),
                                                                sDefaultCurrencyCode));
        // BT-109 Invoice total amount without VAT
        if (aSTSHMS.hasTaxBasisTotalAmountEntries ())
          aUBLMonetaryTotal.setTaxExclusiveAmount (copyAmount (aSTSHMS.getTaxBasisTotalAmountAtIndex (0),
                                                               new TaxExclusiveAmountType (),
                                                               sDefaultCurrencyCode));
        // BT-112 Invoice total amount with VAT
        if (aSTSHMS.hasGrandTotalAmountEntries ())
          aUBLMonetaryTotal.setTaxInclusiveAmount (copyAmount (aSTSHMS.getGrandTotalAmountAtIndex (0),
                                                               new TaxInclusiveAmountType (),
                                                               sDefaultCurrencyCode));
        // BT-107 Sum of allowances on document level
        if (aSTSHMS.hasAllowanceTotalAmountEntries ())
          aUBLMonetaryTotal.setAllowanceTotalAmount (copyAmount (aSTSHMS.getAllowanceTotalAmountAtIndex (0),
                                                                 new AllowanceTotalAmountType (),
                                                                 sDefaultCurrencyCode));
        // BT-108 Sum of charges on document level
        if (aSTSHMS.hasChargeTotalAmountEntries ())
          aUBLMonetaryTotal.setChargeTotalAmount (copyAmount (aSTSHMS.getChargeTotalAmountAtIndex (0),
                                                              new ChargeTotalAmountType (),
                                                              sDefaultCurrencyCode));
        // BT-113 Paid amount
        if (aSTSHMS.hasTotalPrepaidAmountEntries ())
          aUBLMonetaryTotal.setPrepaidAmount (copyAmount (aSTSHMS.getTotalPrepaidAmountAtIndex (0),
                                                          new PrepaidAmountType (),
                                                          sDefaultCurrencyCode));
        // BT-114 Rounding amount
        if (aSTSHMS.hasRoundingAmountEntries ())
        {
          // Work around
          // https://github.com/ConnectingEurope/eInvoicing-EN16931/issues/242
          // Fixed in release 1.3.4 of EN rules, but check left in for
          // compatibility
          if (BigHelper.isNE0 (aSTSHMS.getRoundingAmountAtIndex (0).getValue ()))
            aUBLMonetaryTotal.setPayableRoundingAmount (copyAmount (aSTSHMS.getRoundingAmountAtIndex (0),
                                                                    new PayableRoundingAmountType (),
                                                                    sDefaultCurrencyCode));
        }
        // BT-115 Amount due for payment
        if (aSTSHMS.hasDuePayableAmountEntries ())
          aUBLMonetaryTotal.setPayableAmount (copyAmount (aSTSHMS.getDuePayableAmountAtIndex (0),
                                                          new PayableAmountType (),
                                                          sDefaultCurrencyCode));
      }
      aUBLInvoice.setLegalMonetaryTotal (aUBLMonetaryTotal);
    }

    // BG-25 INVOICE LINE
    for (final SupplyChainTradeLineItemType aLineItem : aSCTT.getIncludedSupplyChainTradeLineItem ())
    {
      final InvoiceLineType aUBLInvoiceLine = new InvoiceLineType ();

      // BT-126 Invoice line identifier
      final DocumentLineDocumentType aDLD = aLineItem.getAssociatedDocumentLineDocument ();
      aUBLInvoiceLine.setID (_copyID (aDLD.getLineID ()));

      // BT-127 Invoice line note
      for (final un.unece.uncefact.data.standard.cii.d25a.rabie.NoteType aLineNote : aDLD.getIncludedNote ())
        ifNotNull (_copyLineNote (aLineNote), aUBLInvoiceLine::addNote);

      // BT-131 Invoice line net amount
      boolean bLineExtensionAmountIsNegative = false;
      final LineTradeSettlementType aLineSettlement = aLineItem.getSpecifiedLineTradeSettlement ();
      final TradeSettlementLineMonetarySummationType aSTSLMS = aLineSettlement.getSpecifiedTradeSettlementLineMonetarySummation ();
      if (aSTSLMS != null)
      {
        if (aSTSLMS.hasLineTotalAmountEntries ())
        {
          aUBLInvoiceLine.setLineExtensionAmount (copyAmount (aSTSLMS.getLineTotalAmountAtIndex (0),
                                                              new LineExtensionAmountType (),
                                                              sDefaultCurrencyCode));
          if (isLT0Strict (aUBLInvoiceLine.getLineExtensionAmountValue ()))
            bLineExtensionAmountIsNegative = true;
        }
      }

      // BT-129/BT-130 Invoiced quantity and unit of measure
      final LineTradeDeliveryType aLineDelivery = aLineItem.getSpecifiedLineTradeDelivery ();
      if (aLineDelivery != null)
      {
        final QuantityType aBilledQuantity = aLineDelivery.getBilledQuantity ();
        if (aBilledQuantity != null)
        {
          aUBLInvoiceLine.setInvoicedQuantity (copyQuantity (aBilledQuantity, new InvoicedQuantityType ()));
        }
      }

      // BT-133 Invoice line Buyer accounting reference
      if (aLineSettlement.hasReceivableSpecifiedTradeAccountingAccountEntries ())
      {
        final TradeAccountingAccountType aLineAA = aLineSettlement.getReceivableSpecifiedTradeAccountingAccountAtIndex (0);
        aUBLInvoiceLine.setAccountingCost (aLineAA.getIDValue ());
      }

      // BG-26 INVOICE LINE PERIOD (BT-134/BT-135)
      final SpecifiedPeriodType aLineBillingPeriod = aLineSettlement.getBillingSpecifiedPeriod ();
      if (aLineBillingPeriod != null)
      {
        final PeriodType aUBLLinePeriod = new PeriodType ();

        final DateTimeType aStartDT = aLineBillingPeriod.getStartDateTime ();
        if (aStartDT != null)
          aUBLLinePeriod.setStartDate (parseDate (aStartDT.getDateTimeString (), aErrorList));

        final DateTimeType aEndDT = aLineBillingPeriod.getEndDateTime ();
        if (aEndDT != null)
          aUBLLinePeriod.setEndDate (parseDate (aEndDT.getDateTimeString (), aErrorList));

        if (aUBLLinePeriod.getStartDate () != null || aUBLLinePeriod.getEndDate () != null)
          aUBLInvoiceLine.addInvoicePeriod (aUBLLinePeriod);
      }

      // BT-132 Referenced purchase order line reference + BT-188 Invoice line purchase order
      // reference + BT-200/BT-201 Invoice line sales order reference (new in EN 16931:2026)
      final LineTradeAgreementType aLineAgreement = aLineItem.getSpecifiedLineTradeAgreement ();
      if (aLineAgreement != null)
      {
        final ReferencedDocumentType aBuyerOrderReference = aLineAgreement.getBuyerOrderReferencedDocument ();
        final ReferencedDocumentType aSellerOrderReference = aLineAgreement.getSellerOrderReferencedDocument ();
        final String sBuyerOrderID = aBuyerOrderReference == null ? null
                                                                  : aBuyerOrderReference.getIssuerAssignedIDValue ();
        final String sSellerOrderID = aSellerOrderReference == null ? null
                                                                    : aSellerOrderReference.getIssuerAssignedIDValue ();
        final boolean bHasBuyerOrderRef = aBuyerOrderReference != null &&
                                          (StringHelper.isNotEmpty (aBuyerOrderReference.getLineIDValue ()) ||
                                           StringHelper.isNotEmpty (sBuyerOrderID));
        final boolean bHasSellerOrderRef = aSellerOrderReference != null &&
                                           (StringHelper.isNotEmpty (aSellerOrderReference.getLineIDValue ()) ||
                                            StringHelper.isNotEmpty (sSellerOrderID));
        if (bHasBuyerOrderRef || bHasSellerOrderRef)
        {
          final OrderLineReferenceType aUBLOrderLineReference = new OrderLineReferenceType ();
          // BT-132
          if (aBuyerOrderReference != null)
            aUBLOrderLineReference.setLineID (copyID (aBuyerOrderReference.getLineID (), new LineIDType ()));
          // cbc:LineID is mandatory in UBL. A line that carries only a sales order reference -
          // BT-200 and BT-201 without BT-132 - would otherwise produce a schema invalid
          // cac:OrderLineReference that starts with cbc:SalesOrderLineID.
          if (StringHelper.isEmpty (aUBLOrderLineReference.getLineIDValue ()))
            aUBLOrderLineReference.setLineID (EN16931CodeLists.MISSING_VALUE_PLACEHOLDER);
          // BT-201 Invoice line sales order line reference - new in EN 16931:2026
          if (aSellerOrderReference != null)
            ifNotEmpty (aSellerOrderReference.getLineIDValue (), aUBLOrderLineReference::setSalesOrderLineID);

          // BT-188 Invoice line purchase order reference + BT-200 Invoice line sales order
          // reference - both new in EN 16931:2026
          if (StringHelper.isNotEmpty (sBuyerOrderID) || StringHelper.isNotEmpty (sSellerOrderID))
          {
            final OrderReferenceType aUBLOrderRef = new OrderReferenceType ();
            // cbc:ID is mandatory in UBL
            aUBLOrderRef.setID (StringHelper.isNotEmpty (sBuyerOrderID) ? sBuyerOrderID : getDefaultOrderRefID ());
            ifNotEmpty (sSellerOrderID, aUBLOrderRef::setSalesOrderID);
            aUBLOrderLineReference.setOrderReference (aUBLOrderRef);
          }
          aUBLInvoiceLine.addOrderLineReference (aUBLOrderLineReference);
        }
      }

      // BT-189/BT-190 despatch advice, BT-191/BT-192 receiving advice and BT-198/BT-199 delivery
      // note references at line level - all new in EN 16931:2026
      {
        final LineTradeDeliveryType aRefLineDelivery = aLineItem.getSpecifiedLineTradeDelivery ();
        if (aRefLineDelivery != null)
        {
          // BT-189 + BT-190
          ifNotNull (_toLineReference (aRefLineDelivery.getDespatchAdviceReferencedDocument ()),
                     aUBLInvoiceLine::addDespatchLineReference);
          // BT-191 + BT-192
          ifNotNull (_toLineReference (aRefLineDelivery.getReceivingAdviceReferencedDocument ()),
                     aUBLInvoiceLine::addReceiptLineReference);

          // BG-37 INVOICE LINE DELIVERY INFORMATION + BG-38 INVOICE LINE DELIVER TO ADDRESS
          // (new in EN 16931:2026), plus BT-198/BT-199 which UBL nests in the same cac:Delivery
          final DeliveryType aUBLDelivery = new DeliveryType ();

          // BT-198 Invoice line delivery note reference
          final ReferencedDocumentType aDeliveryNote = aRefLineDelivery.getDeliveryNoteReferencedDocument ();
          if (aDeliveryNote != null)
          {
            ifNotNull (_toDocumentReference (aDeliveryNote.getIssuerAssignedIDValue ()),
                       aUBLDelivery::addDeliveryNoteDocumentReference);
            // BT-199 Invoice line delivery note line reference
            if (StringHelper.isNotEmpty (aDeliveryNote.getLineIDValue ()))
            {
              final LineReferenceType aUBLLineRef = new LineReferenceType ();
              aUBLLineRef.setLineID (aDeliveryNote.getLineIDValue ());
              aUBLDelivery.addDeliveryNoteLineReference (aUBLLineRef);
            }
          }

          // BT-187 Invoice line actual delivery date
          if (aRefLineDelivery.getActualDeliverySupplyChainEvent () != null &&
              aRefLineDelivery.getActualDeliverySupplyChainEvent ().getOccurrenceDateTime () != null)
            ifNotNull (parseDate (aRefLineDelivery.getActualDeliverySupplyChainEvent ()
                                                  .getOccurrenceDateTime ()
                                                  .getDateTimeString (), aErrorList),
                       aUBLDelivery::setActualDeliveryDate);

          final TradePartyType aLineShipTo = aRefLineDelivery.getShipToTradeParty ();
          if (aLineShipTo != null)
          {
            // BT-185 Invoice line deliver to party name
            if (StringHelper.isNotEmpty (aLineShipTo.getNameValue ()))
            {
              final PartyType aUBLDeliveryParty = new PartyType ();
              final PartyNameType aUBLPartyName = new PartyNameType ();
              aUBLPartyName.setName (aLineShipTo.getNameValue ());
              aUBLDeliveryParty.addPartyName (aUBLPartyName);
              aUBLDelivery.setDeliveryParty (aUBLDeliveryParty);
            }

            final oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_25.LocationType aUBLLocation = new oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_25.LocationType ();
            // BT-186 + BT-186-1 Invoice line deliver to location identifier
            ifNotNull (_extractFirstPartyID (aLineShipTo), aUBLLocation::setID);
            // BG-38 INVOICE LINE DELIVER TO ADDRESS (BT-203 to BT-209)
            if (aLineShipTo.getPostalTradeAddress () != null)
              aUBLLocation.setAddress (_convertPostalAddress (aLineShipTo.getPostalTradeAddress ()));

            if (aUBLLocation.getID () != null || aUBLLocation.getAddress () != null)
              aUBLDelivery.setDeliveryLocation (aUBLLocation);
          }

          if (aUBLDelivery.hasDeliveryNoteDocumentReferenceEntries () ||
              aUBLDelivery.hasDeliveryNoteLineReferenceEntries () ||
              aUBLDelivery.getActualDeliveryDate () != null ||
              aUBLDelivery.getDeliveryParty () != null ||
              aUBLDelivery.getDeliveryLocation () != null)
            aUBLInvoiceLine.addDelivery (aUBLDelivery);
        }
      }

      // BG-39 LINE-LEVEL PRECEDING INVOICE REFERENCE (BT-217/BT-218/BT-219/BT-220)
      // New in EN 16931:2026
      {
        final LineTradeSettlementType aRefLineSettlement = aLineItem.getSpecifiedLineTradeSettlement ();
        if (aRefLineSettlement != null)
          for (final ReferencedDocumentType aRD : aRefLineSettlement.getInvoiceReferencedDocument ())
          {
            // BT-217 Line-level preceding invoice reference - mandatory within BG-39
            if (StringHelper.isEmpty (aRD.getIssuerAssignedIDValue ()))
              continue;

            final DocumentReferenceType aUBLDocRef = new DocumentReferenceType ();
            aUBLDocRef.setID (aRD.getIssuerAssignedIDValue ());
            // BT-218 Line-level preceding invoice issue date.
            // The source document named cbc:IssueTime, which is an xs:time and cannot hold a date.
            // Corrected to cbc:IssueDate, consistent with BT-26 at header level - see finding 7 in
            // docs/en16931-2026-syntax.md.
            if (aRD.getFormattedIssueDateTime () != null)
              ifNotNull (parseDate (aRD.getFormattedIssueDateTime ().getDateTimeString (), aErrorList),
                         aUBLDocRef::setIssueDate);
            // BT-219 Line-level preceding invoice type code
            ifNotEmpty (aRD.getTypeCodeValue (), aUBLDocRef::setDocumentTypeCode);

            final BillingReferenceType aUBLBillingRef = new BillingReferenceType ();
            aUBLBillingRef.setInvoiceDocumentReference (aUBLDocRef);
            // BT-220 Line-level preceding invoice line reference
            if (StringHelper.isNotEmpty (aRD.getLineIDValue ()))
            {
              final BillingReferenceLineType aUBLBillingRefLine = new BillingReferenceLineType ();
              aUBLBillingRefLine.setID (aRD.getLineIDValue ());
              aUBLBillingRef.addBillingReferenceLine (aUBLBillingRefLine);
            }
            aUBLInvoiceLine.addBillingReference (aUBLBillingRef);
          }
      }

      // BT-128/BT-128-1 Invoice line object identifier
      // EN 16931 only defines TypeCode="130" at line level. We don't filter here
      // because _convertDocumentReference already propagates TypeCode as
      // DocumentTypeCode, and dropping unknown type codes would silently lose data.
      for (final ReferencedDocumentType aLineReferencedDocument : aLineSettlement.getAdditionalReferencedDocument ())
      {
        final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aLineReferencedDocument, aErrorList);
        if (aUBLDocRef != null)
          aUBLInvoiceLine.addDocumentReference (aUBLDocRef);
      }

      // BG-27 INVOICE LINE ALLOWANCES / BG-28 INVOICE LINE CHARGES
      for (final TradeAllowanceChargeType aLineAllowanceCharge : aLineSettlement.getSpecifiedTradeAllowanceCharge ())
      {
        ETriState eIsCharge = ETriState.UNDEFINED;
        if (aLineAllowanceCharge.getChargeIndicator () != null)
          eIsCharge = parseIndicator (aLineAllowanceCharge.getChargeIndicator (), aErrorList);
        else
          aErrorList.add (buildError (new String [] { "CrossIndustryInvoice",
                                                      "SupplyChainTradeTransaction",
                                                      "IncludedSupplyChainTradeLineItem",
                                                      "SpecifiedLineTradeSettlement",
                                                      "SpecifiedTradeAllowanceCharge" },
                                      "Failed to determine if SpecifiedTradeAllowanceCharge is an Allowance or a Charge"));
        if (eIsCharge.isDefined ())
        {
          final AllowanceChargeType aUBLLineAllowanceCharge = new AllowanceChargeType ();
          aUBLLineAllowanceCharge.setChargeIndicator (eIsCharge.getAsBooleanValue ());
          _copyAllowanceCharge (aLineAllowanceCharge, aUBLLineAllowanceCharge, sDefaultCurrencyCode);
          aUBLInvoiceLine.addAllowanceCharge (aUBLLineAllowanceCharge);
        }
      }

      // BG-31 ITEM INFORMATION
      final ItemType aUBLItem = new ItemType ();
      final TradeProductType aLineProduct = aLineItem.getSpecifiedTradeProduct ();
      if (aLineProduct != null)
      {
        // BT-154 Item description
        // CII D25A: Description is a 0..n element
        for (final TextType aDescription : aLineProduct.getDescription ())
          ifNotNull (copyName (aDescription, new DescriptionType ()), aUBLItem::addDescription);

        // BT-153 Item name
        if (aLineProduct.hasNameEntries ())
          ifNotNull (copyName (aLineProduct.getNameAtIndex (0), new NameType ()), aUBLItem::addName);

        // BT-156 Item Buyer's identifier
        final IDType aBuyerAssignedID = aLineProduct.getBuyerAssignedID ();
        if (aBuyerAssignedID != null)
        {
          final ItemIdentificationType aUBLID = new ItemIdentificationType ();
          aUBLID.setID (_copyID (aBuyerAssignedID));
          if (StringHelper.isNotEmpty (aUBLID.getIDValue ()))
            aUBLItem.setBuyersItemIdentification (aUBLID);
        }

        // BT-155 Item Seller's identifier
        final IDType aSellerAssignedID = aLineProduct.getSellerAssignedID ();
        if (aSellerAssignedID != null)
        {
          final ItemIdentificationType aUBLID = new ItemIdentificationType ();
          aUBLID.setID (_copyID (aSellerAssignedID));
          if (StringHelper.isNotEmpty (aUBLID.getIDValue ()))
            aUBLItem.setSellersItemIdentification (aUBLID);
        }

        // BT-157/BT-157-1 Item standard identifier
        final IDType aGlobalID = aLineProduct.getGlobalID ();
        if (aGlobalID != null)
        {
          final ItemIdentificationType aUBLID = new ItemIdentificationType ();
          aUBLID.setID (_copyID (aGlobalID));
          if (StringHelper.isNotEmpty (aUBLID.getIDValue ()))
            aUBLItem.setStandardItemIdentification (aUBLID);
        }

        // BT-159 Item country of origin
        final TradeCountryType aOriginCountry = aLineProduct.getOriginTradeCountry ();
        if (aOriginCountry != null)
        {
          final CountryType aUBLCountry = new CountryType ();
          aUBLCountry.setIdentificationCode (aOriginCountry.getIDValue ());
          if (aOriginCountry.hasNameEntries ())
            aUBLCountry.setName (copyName (aOriginCountry.getNameAtIndex (0), new NameType ()));
          aUBLItem.setOriginCountry (aUBLCountry);
        }

        // BT-158/BT-158-1/BT-158-2 Item classification identifier
        for (final ProductClassificationType aLineProductClassification : aLineProduct.getDesignatedProductClassification ())
        {
          final CodeType aClassCode = aLineProductClassification.getClassCode ();
          if (aClassCode != null)
          {
            final CommodityClassificationType aUBLCommodityClassification = new CommodityClassificationType ();
            aUBLCommodityClassification.setItemClassificationCode (copyCode (aClassCode,
                                                                             new ItemClassificationCodeType ()));
            if (aUBLCommodityClassification.getItemClassificationCode () != null)
              aUBLItem.addCommodityClassification (aUBLCommodityClassification);
          }
        }
      }

      // BG-30 LINE VAT INFORMATION (BT-151/BT-151-1/BT-152)
      for (final TradeTaxType aTradeTax : aLineSettlement.getApplicableTradeTax ())
      {
        final TaxCategoryType aUBLTaxCategory = new TaxCategoryType ();
        aUBLTaxCategory.setID (aTradeTax.getCategoryCodeValue ());
        if (aTradeTax.getRateApplicablePercentValue () != null)
          aUBLTaxCategory.setPercent (BigHelper.getWithoutTrailingZeroes (aTradeTax.getRateApplicablePercentValue ()));

        // BT-194 Invoiced item exemption reason text - new in EN 16931:2026
        ifNotEmpty (aTradeTax.getExemptionReasonValue (),
                    x -> aUBLTaxCategory.addTaxExemptionReason (new TaxExemptionReasonType (x)));
        // BT-195 Invoiced item VAT exemption reason and specification code - new in EN 16931:2026
        ifNotEmpty (aTradeTax.getExemptionReasonCodeValue (), aUBLTaxCategory::setTaxExemptionReasonCode);
        // BT-196 Goods/services code - new in EN 16931:2026
        ifNotEmpty (aTradeTax.getSupplyTypeCodeValue (), aUBLTaxCategory::setSupplyTypeCode);

        final TaxSchemeType aUBLTaxScheme = new TaxSchemeType ();
        aUBLTaxScheme.setID (getVATScheme ());
        aUBLTaxCategory.setTaxScheme (aUBLTaxScheme);
        aUBLItem.addClassifiedTaxCategory (aUBLTaxCategory);
      }

      if (aLineProduct != null)
      {
        // BG-32 ITEM ATTRIBUTES (BT-160/BT-161)
        for (final ProductCharacteristicType aAPC : aLineProduct.getApplicableProductCharacteristic ())
          if (aAPC.hasDescriptionEntries ())
          {
            final ItemPropertyType aUBLAdditionalItem = new ItemPropertyType ();
            // BT-160 Item attribute name
            aUBLAdditionalItem.setName (copyName (aAPC.getDescriptionAtIndex (0), new NameType ()));
            // BT-211 Item attribute code - new in EN 16931:2026
            ifNotEmpty (aAPC.getTypeCodeValue (), aUBLAdditionalItem::setNameCode);
            // BT-161a Item attribute value as text
            if (aAPC.hasValueEntries ())
              aUBLAdditionalItem.setValue (aAPC.getValueAtIndex (0).getValue ());
            else
              // BT-161b Item attribute value as a measure, with BT-212 as its unit of measure.
              // Rule CII-SR-504 allows exactly one of the two.
              if (aAPC.getValueMeasure () != null && aAPC.getValueMeasure ().getValue () != null)
              {
                final ValueQuantityType aUBLValueQuantity = new ValueQuantityType ();
                aUBLValueQuantity.setValue (aAPC.getValueMeasure ().getValue ());
                // BT-212
                aUBLValueQuantity.setUnitCode (aAPC.getValueMeasure ().getUnitCode ());
                aUBLAdditionalItem.setValueQuantity (aUBLValueQuantity);
              }
            if (aUBLAdditionalItem.getName () != null)
              aUBLItem.addAdditionalItemProperty (aUBLAdditionalItem);
          }
      }

      final PriceType aUBLPrice = new PriceType ();
      boolean bUsePrice = false;

      final AllowanceChargeType aUBLPriceAllowanceCharge = new AllowanceChargeType ();
      aUBLPriceAllowanceCharge.setChargeIndicator (false);
      aUBLPrice.addAllowanceCharge (aUBLPriceAllowanceCharge);
      boolean bUsePriceAC = false;

      if (aLineAgreement != null)
      {
        String sBT150 = null;
        final TradePriceType aGPPTP = aLineAgreement.getGrossPriceProductTradePrice ();
        if (aGPPTP != null)
        {
          if (aGPPTP.hasAppliedTradeAllowanceChargeEntries ())
          {
            // BT-147 Item Price Discount with BT-147-1 the discount indicator (optional)
            final var aTAC = aGPPTP.getAppliedTradeAllowanceChargeAtIndex (0);
            if (aTAC.hasActualAmountEntries ())
            {
              final AmountType aBT147 = aTAC.getActualAmountAtIndex (0);
              if (aBT147 != null)
              {
                aUBLPriceAllowanceCharge.setAmount (copyAmount (aBT147,
                                                                new oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.AmountType (),
                                                                sDefaultCurrencyCode));
                bUsePriceAC = aUBLPriceAllowanceCharge.getAmount () != null;
              }
            }
          }
          if (aGPPTP.hasChargeAmountEntries ())
          {
            // BT-148 Item Gross Price with BT-148-1 the discount indicator (optional)
            final AmountType aBT148 = aGPPTP.getChargeAmountAtIndex (0);
            if (aBT148 != null)
            {
              aUBLPriceAllowanceCharge.setBaseAmount (copyAmount (aBT148, new BaseAmountType (), sDefaultCurrencyCode));
              if (!bUsePriceAC)
              {
                // Make sure the AC gets printed
                // Set "0" discount
                aUBLPriceAllowanceCharge.setAmount (BigDecimal.ZERO).setCurrencyID (sDefaultCurrencyCode);
                bUsePriceAC = true;
              }
            }
          }
          if (aGPPTP.getBasisQuantity () != null)
          {
            // BT-150 Item Price Base Quantity Unit of Measure Code
            sBT150 = aGPPTP.getBasisQuantity ().getUnitCode ();
          }
        }
        final TradePriceType aNPPTP = aLineAgreement.getNetPriceProductTradePrice ();
        if (aNPPTP != null)
        {
          if (aNPPTP.hasChargeAmountEntries ())
          {
            // BT-146 Item Net Price (mandatory)
            aUBLPrice.setPriceAmount (copyAmount (aNPPTP.getChargeAmountAtIndex (0),
                                                  new PriceAmountType (),
                                                  sDefaultCurrencyCode));
            // Only use the price if BT-146 is present
            bUsePrice = aUBLPrice.getPriceAmount () != null;
          }

          // Prefer gross over net
          // BT-149 Item Price Base Quantity (optional)
          var aBT149 = aGPPTP != null ? aGPPTP.getBasisQuantity () : null;
          if (aBT149 == null)
            aBT149 = aNPPTP.getBasisQuantity ();

          if (aBT149 != null)
          {
            // BT-149 Item Price Base Quantity (optional)
            aUBLPrice.setBaseQuantity (copyQuantity (aBT149, new BaseQuantityType ()));
            // BT-150 prefer gross unitCode, fall back to net unitCode
            if (aUBLPrice.getBaseQuantity () != null)
            {
              if (sBT150 != null)
                aUBLPrice.getBaseQuantity ().setUnitCode (sBT150);
              else
                if (aNPPTP.getBasisQuantity () != null)
                  aUBLPrice.getBaseQuantity ().setUnitCode (aNPPTP.getBasisQuantity ().getUnitCode ());
            }
          }
        }
      }

      if (aUBLInvoiceLine.getInvoicedQuantityValue () != null)
        swapQuantityAndPriceIfNeeded (bLineExtensionAmountIsNegative,
                                      aUBLInvoiceLine.getInvoicedQuantityValue (),
                                      aUBLInvoiceLine::setInvoicedQuantity,
                                      bUsePrice ? aUBLPrice.getPriceAmountValue () : null,
                                      bUsePrice ? aUBLPrice::setPriceAmount : null,
                                      aErrorList);

      if (bUsePrice)
      {
        if (!bUsePriceAC)
          aUBLPrice.setAllowanceCharge (null);
        aUBLInvoiceLine.setPrice (aUBLPrice);
      }

      aUBLInvoiceLine.setItem (aUBLItem);

      aUBLInvoice.addInvoiceLine (aUBLInvoiceLine);
    }

    return aUBLInvoice;
  }

  @Nullable
  public CreditNoteType convertToCreditNote (@NonNull final CrossIndustryInvoiceType aCIICreditNote,
                                             @NonNull final ErrorList aErrorList)
  {
    ValueEnforcer.notNull (aCIICreditNote, "CIICreditNote");
    ValueEnforcer.notNull (aErrorList, "ErrorList");

    final ExchangedDocumentType aED = aCIICreditNote.getExchangedDocument ();
    final SupplyChainTradeTransactionType aSCTT = aCIICreditNote.getSupplyChainTradeTransaction ();
    if (aSCTT == null)
    {
      // Mandatory element
      return null;
    }

    final HeaderTradeAgreementType aHeaderAgreement = aSCTT.getApplicableHeaderTradeAgreement ();
    final HeaderTradeDeliveryType aHeaderDelivery = aSCTT.getApplicableHeaderTradeDelivery ();
    final HeaderTradeSettlementType aHeaderSettlement = aSCTT.getApplicableHeaderTradeSettlement ();
    if (aHeaderAgreement == null || aHeaderDelivery == null || aHeaderSettlement == null)
    {
      // All mandatory elements
      return null;
    }

    final CreditNoteType aUBLCreditNote = new CreditNoteType ();
    if (false)
      aUBLCreditNote.setUBLVersionID (UBL_VERSION);

    final ExchangedDocumentContextType aEDC = aCIICreditNote.getExchangedDocumentContext ();
    if (aEDC != null)
    {
      if (aEDC.hasBusinessProcessSpecifiedDocumentContextParameterEntries ())
      {
        // BT-23
        aUBLCreditNote.setProfileID (aEDC.getBusinessProcessSpecifiedDocumentContextParameterAtIndex (0).getIDValue ());
      }
      if (aEDC.hasGuidelineSpecifiedDocumentContextParameterEntries ())
      {
        // BT-24
        aUBLCreditNote.setCustomizationID (aEDC.getGuidelineSpecifiedDocumentContextParameterAtIndex (0).getIDValue ());
      }
    }

    // Overwrite with custom values, if provided
    if (StringHelper.isNotEmpty (getProfileID ()))
      aUBLCreditNote.setProfileID (getProfileID ());
    if (StringHelper.isNotEmpty (getCustomizationID ()))
      aUBLCreditNote.setCustomizationID (getCustomizationID ());

    // BT-1 Invoice number
    if (aED != null)
      aUBLCreditNote.setID (aED.getIDValue ());

    // Mandatory supplier
    final SupplierPartyType aUBLSupplier = new SupplierPartyType ();
    aUBLCreditNote.setAccountingSupplierParty (aUBLSupplier);

    // Mandatory customer
    final CustomerPartyType aUBLCustomer = new CustomerPartyType ();
    aUBLCreditNote.setAccountingCustomerParty (aUBLCustomer);

    // BT-2 Invoice issue date + BT-166 Invoice issue time
    // CII represents both with a single element; @format "102" is date only (BT-2-1) and
    // @format "208" is date and time (BT-166-1).
    {
      final un.unece.uncefact.data.standard.cii.d25a.udt.DateTimeType.DateTimeString aDTS = aED == null ||
                                                                                            aED.getIssueDateTime () == null ? null
                                                                                                                            : aED.getIssueDateTime ()
                                                                                                                                 .getDateTimeString ();
      if (aDTS != null)
      {
        final EEN16931DateFormatCode eFormat = EEN16931DateFormatCode.getFromIDOrDefault (aDTS.getFormat ());
        if (eFormat != null && eFormat.hasTime ())
        {
          final XMLOffsetDateTime aIssueDateTime = parseDateTime (aDTS.getValue (), aDTS.getFormat (), aErrorList);
          if (aIssueDateTime != null)
          {
            aUBLCreditNote.setIssueDate (aIssueDateTime.toLocalDate ());
            // BT-166
            aUBLCreditNote.setIssueTime (aIssueDateTime.toXMLOffsetTime ());
          }
        }
        else
        {
          final LocalDate aIssueDate = parseDate (aDTS, aErrorList);
          if (aIssueDate != null)
            aUBLCreditNote.setIssueDate (aIssueDate);
        }
      }
    }

    // BT-9 Payment due date
    // Since UBL 2.2 the CreditNote has a native cbc:DueDate, so the EN 16931:2017 workaround of
    // using PaymentMeans/PaymentDueDate is no longer needed.
    {
      LocalDate aDueDate = null;
      for (final TradePaymentTermsType aPaymentTerms : aHeaderSettlement.getSpecifiedTradePaymentTerms ())
        if (aPaymentTerms.getDueDateDateTime () != null)
        {
          aDueDate = parseDate (aPaymentTerms.getDueDateDateTime ().getDateTimeString (), aErrorList);
          if (aDueDate != null)
            break;
        }
      if (aDueDate != null)
        aUBLCreditNote.setDueDate (aDueDate);
    }

    // BT-3 Invoice type code
    if (aED != null)
      aUBLCreditNote.setCreditNoteTypeCode (aED.getTypeCodeValue ());

    // BG-1 INVOICE NOTE (BT-21/BT-22)
    if (aED != null)
      for (final un.unece.uncefact.data.standard.cii.d25a.rabie.NoteType aEDNote : aED.getIncludedNote ())
        ifNotNull (_copyAnnotation (aEDNote), aUBLCreditNote::addAnnotation);

    // BT-7 TaxPointDate
    for (final TradeTaxType aTradeTax : aHeaderSettlement.getApplicableTradeTax ())
    {
      if (aTradeTax.getTaxPointDate () != null)
      {
        final LocalDate aTaxPointDate = parseDate (aTradeTax.getTaxPointDate ().getDateString (), aErrorList);
        if (aTaxPointDate != null)
        {
          // Use the first tax point date only
          aUBLCreditNote.setTaxPointDate (aTaxPointDate);
          break;
        }
      }
    }

    // BT-5 Invoice currency code
    final String sDefaultCurrencyCode = aHeaderSettlement.getInvoiceCurrencyCodeValue ();
    aUBLCreditNote.setDocumentCurrencyCode (sDefaultCurrencyCode);

    // BT-167 VAT accounting currency exchange rate + BT-167-1 target and BT-167-2 source currency
    // New in EN 16931:2026
    {
      final TradeCurrencyExchangeType aExchange = aHeaderSettlement.getInvoiceApplicableTradeCurrencyExchange ();
      if (aExchange != null && aExchange.getConversionRateValue () != null)
      {
        final ExchangeRateType aUBLExchangeRate = new ExchangeRateType ();
        aUBLExchangeRate.setCalculationRate (aExchange.getConversionRateValue ());
        // BT-167-1
        ifNotEmpty (aExchange.getTargetCurrencyCodeValue (), aUBLExchangeRate::setTargetCurrencyCode);
        // BT-167-2
        ifNotEmpty (aExchange.getSourceCurrencyCodeValue (), aUBLExchangeRate::setSourceCurrencyCode);
        aUBLCreditNote.setTaxExchangeRate (aUBLExchangeRate);
      }
    }

    // BT-6 VAT accounting currency code
    if (aHeaderSettlement.getTaxCurrencyCodeValue () != null)
    {
      aUBLCreditNote.setTaxCurrencyCode (aHeaderSettlement.getTaxCurrencyCodeValue ());
    }

    // BT-19 Buyer accounting reference
    for (final TradeAccountingAccountType aAccount : aHeaderSettlement.getReceivableSpecifiedTradeAccountingAccount ())
    {
      final String sID = aAccount.getIDValue ();
      if (StringHelper.isNotEmpty (sID))
      {
        // Use the first ID
        aUBLCreditNote.setAccountingCost (sID);
        break;
      }
    }

    // BT-10 Buyer reference + BT-10-1 Scheme identifier
    // Since UBL 2.5 / CII D25A this is the 0..n cac:BuyerAssignedReference element
    for (final IDType aCIIBuyerRef : aHeaderAgreement.getBuyerReferenceID ())
      if (StringHelper.isNotEmpty (aCIIBuyerRef.getValue ()))
      {
        final BuyerAssignedReferenceType aUBLBuyerRef = new BuyerAssignedReferenceType ();
        aUBLBuyerRef.addBuyerReference (new BuyerReferenceType (aCIIBuyerRef.getValue ()));
        // BT-10-1
        ifNotEmpty (aCIIBuyerRef.getSchemeID (), aUBLBuyerRef::setBuyerReferenceCode);
        aUBLCreditNote.addBuyerAssignedReference (aUBLBuyerRef);
      }

    // BG-14 INVOICING PERIOD (BT-73/BT-74)
    {
      final PeriodType aUBLPeriod = new PeriodType ();
      final SpecifiedPeriodType aSPT = aHeaderSettlement.getBillingSpecifiedPeriod ();
      if (aSPT != null)
      {
        final DateTimeType aStartDT = aSPT.getStartDateTime ();
        if (aStartDT != null)
          aUBLPeriod.setStartDate (parseDate (aStartDT.getDateTimeString (), aErrorList));

        final DateTimeType aEndDT = aSPT.getEndDateTime ();
        if (aEndDT != null)
          aUBLPeriod.setEndDate (parseDate (aEndDT.getDateTimeString (), aErrorList));
      }

      // BT-8 Value added tax point date code
      if (aHeaderSettlement.hasApplicableTradeTaxEntries ())
      {
        final TradeTaxType aTradeTax = aHeaderSettlement.getApplicableTradeTaxAtIndex (0);
        if (StringHelper.isNotEmpty (aTradeTax.getDueDateTypeCodeValue ()))
          aUBLPeriod.addDescriptionCode (new DescriptionCodeType (EN16931CodeLists.mapDueDateTypeCodeCIIToUBL (aTradeTax.getDueDateTypeCodeValue ())));
      }

      if (aUBLPeriod.getStartDate () != null ||
          aUBLPeriod.getEndDate () != null ||
          aUBLPeriod.hasDescriptionCodeEntries ())
        aUBLCreditNote.addInvoicePeriod (aUBLPeriod);
    }

    // BT-13 Purchase order reference + BT-14 Sales order reference
    {
      final OrderReferenceType aUBLOrderRef = _createUBLOrderRef (aHeaderAgreement.getBuyerOrderReferencedDocument (),
                                                                  aHeaderAgreement.getSellerOrderReferencedDocument ());
      aUBLCreditNote.setOrderReference (aUBLOrderRef);
    }

    // BG-3 PRECEDING INVOICE REFERENCE (BT-25/BT-26)
    {
      // CII D25A: InvoiceReferencedDocument is a 0..n element, matching BG-3
      for (final ReferencedDocumentType aRD : aHeaderSettlement.getInvoiceReferencedDocument ())
      {
        final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aRD, aErrorList);
        if (aUBLDocRef != null)
        {
          // BT-202 Preceding invoice type code - new in EN 16931:2026
          ifNotEmpty (aRD.getTypeCodeValue (), aUBLDocRef::setDocumentTypeCode);

          final BillingReferenceType aUBLBillingRef = new BillingReferenceType ();
          // Must be the InvoiceDocumentReference - even for CreditNotes
          aUBLBillingRef.setInvoiceDocumentReference (aUBLDocRef);
          aUBLCreditNote.addBillingReference (aUBLBillingRef);
        }
      }
    }

    // BT-16 Despatch advice reference
    {
      final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aHeaderDelivery.getDespatchAdviceReferencedDocument (),
                                                                          aErrorList);
      if (aUBLDocRef != null)
        aUBLCreditNote.addDespatchDocumentReference (aUBLDocRef);
    }

    // BT-15 Receiving advice reference
    {
      final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aHeaderDelivery.getReceivingAdviceReferencedDocument (),
                                                                          aErrorList);
      if (aUBLDocRef != null)
        aUBLCreditNote.addReceiptDocumentReference (aUBLDocRef);
    }

    // BT-197 Delivery note reference - new in EN 16931:2026
    {
      final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aHeaderDelivery.getDeliveryNoteReferencedDocument (),
                                                                          aErrorList);
      if (aUBLDocRef != null)
        aUBLCreditNote.addDeliveryNoteDocumentReference (aUBLDocRef);
    }

    // BT-17 Tender or lot reference (OriginatorDocumentReference)
    {
      for (final ReferencedDocumentType aRD : aHeaderAgreement.getAdditionalReferencedDocument ())
      {
        // Use for "Tender or lot reference" with TypeCode "50" (BT-17)
        if (EN16931CodeLists.isOriginatorDocumentReferenceTypeCode (aRD.getTypeCodeValue ()))
        {
          final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aRD, aErrorList);
          if (aUBLDocRef != null)
          {
            // Explicitly disallowed here
            aUBLDocRef.setDocumentTypeCode ((DocumentTypeCodeType) null);
            aUBLCreditNote.addOriginatorDocumentReference (aUBLDocRef);
          }
        }
      }
    }

    // BT-12 Contract reference
    {
      final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aHeaderAgreement.getContractReferencedDocument (),
                                                                          aErrorList);
      if (aUBLDocRef != null)
        aUBLCreditNote.addContractDocumentReference (aUBLDocRef);
    }

    // BG-24 ADDITIONAL SUPPORTING DOCUMENTS + BT-18/BT-18-1/BT-18-2 Invoiced object identifier
    {
      for (final ReferencedDocumentType aRD : aHeaderAgreement.getAdditionalReferencedDocument ())
      {
        // Except OriginatorDocumentReference (BT-17/BT-17-1)
        if (!EN16931CodeLists.isOriginatorDocumentReferenceTypeCode (aRD.getTypeCodeValue ()))
        {
          final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aRD, aErrorList);
          if (aUBLDocRef != null)
          {
            _applySupportingDocumentTypeCode (aRD, aUBLDocRef);
            aUBLCreditNote.addAdditionalDocumentReference (aUBLDocRef);
          }
        }
      }
    }

    // BT-11 Project reference
    // Since UBL 2.2 the CreditNote has a native cac:ProjectReference, so the EN 16931:2017
    // workaround of using AdditionalDocumentReference is no longer needed.
    {
      final ProcuringProjectType aSpecifiedProcuring = aHeaderAgreement.getSpecifiedProcuringProject ();
      if (aSpecifiedProcuring != null)
      {
        final String sID = aSpecifiedProcuring.getIDValue ();
        if (StringHelper.isNotEmpty (sID))
        {
          final ProjectReferenceType aUBLProjectRef = new ProjectReferenceType ();
          aUBLProjectRef.setID (sID);
          aUBLCreditNote.addProjectReference (aUBLProjectRef);
        }
      }
    }

    // BG-4 SELLER
    {
      final TradePartyType aSellerParty = aHeaderAgreement.getSellerTradeParty ();
      if (aSellerParty != null)
      {
        // BT-27 Seller name
        final PartyType aUBLParty = _convertParty (aSellerParty, true, true);

        // BT-31/BT-32 Seller VAT/tax registration
        for (final TaxRegistrationType aTaxRegistration : aSellerParty.getSpecifiedTaxRegistration ())
        {
          final PartyTaxSchemeType aUBLPartyTaxScheme = _convertPartyTaxScheme (aTaxRegistration);
          if (aUBLPartyTaxScheme != null)
            aUBLParty.addPartyTaxScheme (aUBLPartyTaxScheme);
        }

        // BT-28/BT-30/BT-30-1/BT-33 Seller legal entity
        _convertPartyLegalEntity (aSellerParty, aUBLParty);

        // BG-6 SELLER CONTACT (BT-41/BT-42/BT-43)
        final ContactType aUBLContact = _convertContact (aSellerParty);
        if (aUBLContact != null)
          aUBLParty.setContact (aUBLContact);

        aUBLSupplier.setParty (aUBLParty);
      }
    }

    // BG-7 BUYER
    {
      final TradePartyType aBuyerParty = aHeaderAgreement.getBuyerTradeParty ();
      if (aBuyerParty != null)
      {
        // BT-44 Buyer name
        final PartyType aUBLParty = _convertParty (aBuyerParty, false, true);

        // BT-48 Buyer VAT identifier
        for (final TaxRegistrationType aTaxRegistration : aBuyerParty.getSpecifiedTaxRegistration ())
        {
          final PartyTaxSchemeType aUBLPartyTaxScheme = _convertPartyTaxScheme (aTaxRegistration);
          if (aUBLPartyTaxScheme != null)
            aUBLParty.addPartyTaxScheme (aUBLPartyTaxScheme);
        }

        // BT-45/BT-47/BT-47-1 Buyer legal entity
        _convertPartyLegalEntity (aBuyerParty, aUBLParty);

        // BG-9 BUYER CONTACT (BT-56/BT-57/BT-58)
        final ContactType aUBLContact = _convertContact (aBuyerParty);
        if (aUBLContact != null)
          aUBLParty.setContact (aUBLContact);

        aUBLCustomer.setParty (aUBLParty);
      }
    }

    // BG-10 PAYEE
    {
      final TradePartyType aPayeeParty = aHeaderSettlement.getPayeeTradeParty ();
      if (aPayeeParty != null)
      {
        // BT-59 Payee name
        final PartyType aUBLParty = _convertParty (aPayeeParty, false, false);

        for (final TaxRegistrationType aTaxRegistration : aPayeeParty.getSpecifiedTaxRegistration ())
        {
          final PartyTaxSchemeType aUBLPartyTaxScheme = _convertPartyTaxScheme (aTaxRegistration);
          if (aUBLPartyTaxScheme != null)
            aUBLParty.addPartyTaxScheme (aUBLPartyTaxScheme);
        }

        // BT-61/BT-61-1 Payee legal registration identifier
        _convertPartyLegalEntity (aPayeeParty, aUBLParty);

        final ContactType aUBLContact = _convertContact (aPayeeParty);
        if (aUBLContact != null)
          aUBLParty.setContact (aUBLContact);

        aUBLCreditNote.setPayeeParty (aUBLParty);
      }
    }

    // BG-11 SELLER TAX REPRESENTATIVE PARTY
    {
      final TradePartyType aTaxRepresentativeParty = aHeaderAgreement.getSellerTaxRepresentativeTradeParty ();
      if (aTaxRepresentativeParty != null)
      {
        // BT-62 Seller tax representative name
        final PartyType aUBLParty = _convertParty (aTaxRepresentativeParty, false, false);

        // BT-63 Seller tax representative VAT identifier
        for (final TaxRegistrationType aTaxRegistration : aTaxRepresentativeParty.getSpecifiedTaxRegistration ())
        {
          final PartyTaxSchemeType aUBLPartyTaxScheme = _convertPartyTaxScheme (aTaxRegistration);
          if (aUBLPartyTaxScheme != null)
            aUBLParty.addPartyTaxScheme (aUBLPartyTaxScheme);
        }

        final ContactType aUBLContact = _convertContact (aTaxRepresentativeParty);
        if (aUBLContact != null)
          aUBLParty.setContact (aUBLContact);

        aUBLCreditNote.setTaxRepresentativeParty (aUBLParty);
      }
    }

    // BG-13 DELIVERY INFORMATION
    {
      final DeliveryType aUBLDelivery = new DeliveryType ();
      boolean bUseDelivery = false;

      // BT-72 Actual delivery date
      final SupplyChainEventType aSCE = aHeaderDelivery.getActualDeliverySupplyChainEvent ();
      if (aSCE != null)
      {
        final DateTimeType aODT = aSCE.getOccurrenceDateTime ();
        if (aODT != null)
        {
          aUBLDelivery.setActualDeliveryDate (parseDate (aODT.getDateTimeString (), aErrorList));
          bUseDelivery = true;
        }
      }

      final TradePartyType aShipToParty = aHeaderDelivery.getShipToTradeParty ();
      if (aShipToParty != null)
      {
        final oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_25.LocationType aUBLDeliveryLocation = new oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_25.LocationType ();
        boolean bUseLocation = false;

        // BT-71/BT-71-1 Deliver to location identifier
        final oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.IDType aUBLID = _extractFirstPartyID (aShipToParty);
        if (aUBLID != null)
        {
          aUBLDeliveryLocation.setID (aUBLID);
          bUseLocation = true;
        }

        // BG-15 DELIVER TO ADDRESS (BT-75 to BT-80, BT-165)
        final TradeAddressType aPostalAddress = aShipToParty.getPostalTradeAddress ();
        if (aPostalAddress != null)
        {
          aUBLDeliveryLocation.setAddress (_convertPostalAddress (aPostalAddress));
          bUseLocation = true;
        }

        if (bUseLocation)
        {
          aUBLDelivery.setDeliveryLocation (aUBLDeliveryLocation);
          bUseDelivery = true;
        }

        // BT-70 Deliver to party name
        final TextType aName = aShipToParty.getName ();
        if (aName != null && StringHelper.isNotEmpty (aName.getValue ()))
        {
          final PartyType aUBLDeliveryParty = new PartyType ();
          final PartyNameType aUBLPartyName = new PartyNameType ();
          aUBLPartyName.setName (copyName (aName, new NameType ()));
          aUBLDeliveryParty.addPartyName (aUBLPartyName);
          aUBLDelivery.setDeliveryParty (aUBLDeliveryParty);
          bUseDelivery = true;
        }
      }

      if (bUseDelivery)
        aUBLCreditNote.addDelivery (aUBLDelivery);
    }

    // BG-16 PAYMENT INSTRUCTIONS
    {
      for (final TradeSettlementPaymentMeansType aPaymentMeans : aHeaderSettlement.getSpecifiedTradeSettlementPaymentMeans ())
      {
        _convertPaymentMeans (aHeaderSettlement,
                              aPaymentMeans,
                              // BT-90: place on Payee if present, otherwise on Seller
                              x -> {
                                if (aUBLCreditNote.getPayeeParty () != null)
                                  _addPartyID (x, aUBLCreditNote.getPayeeParty ());
                                else
                                  _addPartyID (x, aUBLCreditNote.getAccountingSupplierParty ().getParty ());
                              },
                              aUBLCreditNote::addPaymentMeans,
                              aErrorList);

        // Allowed again in 1.2.1: exactly 2
        if (false)
          // Since v1.2.0 only one is allowed
          if (true)
            break;
      }
    }

    // BG-34 CHARGES ON BEHALF OF A THIRD PARTY (BT-179/BT-179-1/BT-180) - new in EN 16931:2026
    // CII holds these in ram:SpecifiedFinancialAdjustment, UBL in cac:CollectionCreditNoteLine
    {
      int nAdjustmentIndex = 0;
      for (final FinancialAdjustmentType aAdjustment : aHeaderSettlement.getSpecifiedFinancialAdjustment ())
      {
        nAdjustmentIndex++;
        final CreditNoteLineType aUBLCollectionLine = new CreditNoteLineType ();

        // BT-179-1 Line identifier. Mandatory in UBL but CII has no counterpart, so a 1 based
        // sequence number is used.
        aUBLCollectionLine.setID (Integer.toString (nAdjustmentIndex));

        // BT-179 Charge amount collected on behalf of a third party
        // CII D25A: ActualAmount is a 0..n element
        if (aAdjustment.hasActualAmountEntries ())
          ifNotNull (copyAmount (aAdjustment.getActualAmountAtIndex (0),
                                 new oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.TaxInclusiveLineExtensionAmountType (),
                                 sDefaultCurrencyCode), aUBLCollectionLine::setTaxInclusiveLineExtensionAmount);

        // BT-180 Charges specification. cac:Item is mandatory in UBL.
        final ItemType aUBLItem = new ItemType ();
        for (final TextType aReason : aAdjustment.getReason ())
          ifNotNull (copyName (aReason, new DescriptionType ()), aUBLItem::addDescription);
        aUBLCollectionLine.setItem (aUBLItem);

        aUBLCreditNote.addCollectionCreditNoteLine (aUBLCollectionLine);
      }
    }

    // BG-33 PAYMENT TERMS (BT-20) + BG-35 EARLY PAYMENT DISCOUNT + BG-36 LATE PAYMENT PENALTY
    // All three groups share cac:PaymentTerms in UBL, but CII keeps them in separate containers.
    // One cac:PaymentTerms is emitted per CII container so that they stay distinguishable.
    {
      for (final TradePaymentTermsType aPaymentTerms : aHeaderSettlement.getSpecifiedTradePaymentTerms ())
      {
        // BG-33 - BT-20 Payment term text
        final PaymentTermsType aUBLPaymenTerms = new PaymentTermsType ();

        for (final TextType aDesc : aPaymentTerms.getDescription ())
          ifNotNull (_copyNote (aDesc), aUBLPaymenTerms::addNote);

        if (aUBLPaymenTerms.hasNoteEntries ())
          aUBLCreditNote.addPaymentTerms (aUBLPaymenTerms);

        // BG-35 EARLY PAYMENT DISCOUNT
        ifNotNull (_convertEarlyPaymentDiscount (aPaymentTerms.getApplicableTradePaymentDiscountTerms (),
                                                 sDefaultCurrencyCode,
                                                 aErrorList), aUBLCreditNote::addPaymentTerms);

        // BG-36 LATE PAYMENT PENALTY
        ifNotNull (_convertLatePaymentPenalty (aPaymentTerms.getApplicableTradePaymentPenaltyTerms (),
                                               sDefaultCurrencyCode,
                                               aErrorList), aUBLCreditNote::addPaymentTerms);
      }
    }

    // BG-20 DOCUMENT LEVEL ALLOWANCES / BG-21 DOCUMENT LEVEL CHARGES
    {
      for (final TradeAllowanceChargeType aAllowanceCharge : aHeaderSettlement.getSpecifiedTradeAllowanceCharge ())
      {
        ETriState eIsCharge = ETriState.UNDEFINED;
        if (aAllowanceCharge.getChargeIndicator () != null)
          eIsCharge = parseIndicator (aAllowanceCharge.getChargeIndicator (), aErrorList);
        else
          aErrorList.add (buildError (new String [] { "CrossIndustryCreditNote",
                                                      "SupplyChainTradeTransaction",
                                                      "ApplicableHeaderTradeSettlement",
                                                      "SpecifiedTradeAllowanceCharge" },
                                      "Failed to determine if SpecifiedTradeAllowanceCharge is an Allowance or a Charge"));
        if (eIsCharge.isDefined ())
        {
          final AllowanceChargeType aUBLAllowanceCharge = new AllowanceChargeType ();
          aUBLAllowanceCharge.setChargeIndicator (eIsCharge.getAsBooleanValue ());
          _copyAllowanceCharge (aAllowanceCharge, aUBLAllowanceCharge, sDefaultCurrencyCode);
          aUBLCreditNote.addAllowanceCharge (aUBLAllowanceCharge);
        }
      }
    }

    final TradeSettlementHeaderMonetarySummationType aSTSHMS = aHeaderSettlement.getSpecifiedTradeSettlementHeaderMonetarySummation ();

    // BG-23 VAT BREAKDOWN + BT-110/BT-111 Tax totals
    {
      TaxTotalType aUBLTaxTotal = null;
      if (aSTSHMS != null && aSTSHMS.hasTaxTotalAmountEntries ())
      {
        // BT-110/BT-110-1 Invoice total VAT amount and its currency, respectively
        // BT-111/BT-111-1 the same in the VAT accounting currency
        for (final AmountType aTaxTotalAmount : aSTSHMS.getTaxTotalAmount ())
        {
          final TaxTotalType aUBLCurTaxTotal = new TaxTotalType ();
          aUBLCurTaxTotal.setTaxAmount (copyAmount (aTaxTotalAmount, new TaxAmountType (), sDefaultCurrencyCode));
          aUBLCreditNote.addTaxTotal (aUBLCurTaxTotal);

          // The VAT breakdown belongs to BT-110, which is in the document currency (BT-5). CII does not
          // define the order of BT-110 and BT-111. Fall back to the first one.
          if (aUBLTaxTotal == null ||
              (!_isInCurrency (aUBLTaxTotal, sDefaultCurrencyCode) &&
               _isInCurrency (aUBLCurTaxTotal, sDefaultCurrencyCode)))
          {
            aUBLTaxTotal = aUBLCurTaxTotal;
          }
        }
      }
      else
      {
        // Mandatory in UBL
        final TaxAmountType aUBLTaxAmount = new TaxAmountType ();
        aUBLTaxAmount.setValue (BigDecimal.ZERO);
        aUBLTaxAmount.setCurrencyID (sDefaultCurrencyCode);

        aUBLTaxTotal = new TaxTotalType ();
        aUBLTaxTotal.setTaxAmount (aUBLTaxAmount);
        aUBLCreditNote.addTaxTotal (aUBLTaxTotal);
      }

      // BG-23 VAT BREAKDOWN subtotals
      for (final TradeTaxType aTradeTax : aHeaderSettlement.getApplicableTradeTax ())
      {
        final TaxSubtotalType aUBLTaxSubtotal = new TaxSubtotalType ();

        // BT-184 VAT breakdown currency - new in EN 16931:2026. If present it takes precedence
        // over the invoice currency for this breakdown.
        final String sBreakdownCurrency = StringHelper.getNotEmpty (aTradeTax.getCurrencyCodeValue (),
                                                                    sDefaultCurrencyCode);

        // BT-116 VAT category taxable amount + BT-116-1 its currency
        if (aTradeTax.hasBasisAmountEntries ())
        {
          aUBLTaxSubtotal.setTaxableAmount (copyAmount (aTradeTax.getBasisAmountAtIndex (0),
                                                        new TaxableAmountType (),
                                                        sBreakdownCurrency));
        }

        // BT-117 VAT category tax amount
        if (aTradeTax.hasCalculatedAmountEntries ())
        {
          aUBLTaxSubtotal.setTaxAmount (copyAmount (aTradeTax.getCalculatedAmountAtIndex (0),
                                                    new TaxAmountType (),
                                                    sBreakdownCurrency));
        }

        final TaxCategoryType aUBLTaxCategory = new TaxCategoryType ();
        // BT-118 VAT category code + BT-118-1 the fixed VAT tax type code
        aUBLTaxCategory.setID (aTradeTax.getCategoryCodeValue ());
        // BT-119 VAT category rate
        if (aTradeTax.getRateApplicablePercentValue () != null)
          aUBLTaxCategory.setPercent (BigHelper.getWithoutTrailingZeroes (aTradeTax.getRateApplicablePercentValue ()));
        // BT-121 VAT exemption reason code
        if (StringHelper.isNotEmpty (aTradeTax.getExemptionReasonCodeValue ()))
          aUBLTaxCategory.setTaxExemptionReasonCode (aTradeTax.getExemptionReasonCodeValue ());
        // BT-120 VAT exemption reason text
        if (aTradeTax.getExemptionReason () != null)
        {
          final TaxExemptionReasonType aUBLTaxExemptionReason = new TaxExemptionReasonType ();
          aUBLTaxExemptionReason.setValue (aTradeTax.getExemptionReason ().getValue ());
          aUBLTaxExemptionReason.setLanguageID (aTradeTax.getExemptionReason ().getLanguageID ());
          aUBLTaxExemptionReason.setLanguageLocaleID (aTradeTax.getExemptionReason ().getLanguageLocaleID ());
          aUBLTaxCategory.addTaxExemptionReason (aUBLTaxExemptionReason);
        }
        // BT-210 VAT breakdown goods/services code - new in EN 16931:2026
        ifNotEmpty (aTradeTax.getSupplyTypeCodeValue (), aUBLTaxCategory::setSupplyTypeCode);

        final TaxSchemeType aUBLTaxScheme = new TaxSchemeType ();
        aUBLTaxScheme.setID (getVATScheme ());
        aUBLTaxCategory.setTaxScheme (aUBLTaxScheme);
        aUBLTaxSubtotal.setTaxCategory (aUBLTaxCategory);

        // BG-23 may be repeated for the VAT accounting currency (BT-6). Each occurrence belongs to the
        // tax total in its own currency, so that BR-CO-14 holds for BT-110 and BT-111 alike.
        _getTaxTotalInCurrency (aUBLCreditNote.getTaxTotal (), sBreakdownCurrency, aUBLTaxTotal).addTaxSubtotal (aUBLTaxSubtotal);
      }
    }

    // BG-22 DOCUMENT TOTALS
    {
      final MonetaryTotalType aUBLMonetaryTotal = new MonetaryTotalType ();
      if (aSTSHMS != null)
      {
        // BT-106 Sum of Invoice line net amount
        if (aSTSHMS.hasLineTotalAmountEntries ())
          aUBLMonetaryTotal.setLineExtensionAmount (copyAmount (aSTSHMS.getLineTotalAmountAtIndex (0),
                                                                new LineExtensionAmountType (),
                                                                sDefaultCurrencyCode));
        // BT-109 Invoice total amount without VAT
        if (aSTSHMS.hasTaxBasisTotalAmountEntries ())
          aUBLMonetaryTotal.setTaxExclusiveAmount (copyAmount (aSTSHMS.getTaxBasisTotalAmountAtIndex (0),
                                                               new TaxExclusiveAmountType (),
                                                               sDefaultCurrencyCode));
        // BT-112 Invoice total amount with VAT
        if (aSTSHMS.hasGrandTotalAmountEntries ())
          aUBLMonetaryTotal.setTaxInclusiveAmount (copyAmount (aSTSHMS.getGrandTotalAmountAtIndex (0),
                                                               new TaxInclusiveAmountType (),
                                                               sDefaultCurrencyCode));
        // BT-107 Sum of allowances on document level
        if (aSTSHMS.hasAllowanceTotalAmountEntries ())
          aUBLMonetaryTotal.setAllowanceTotalAmount (copyAmount (aSTSHMS.getAllowanceTotalAmountAtIndex (0),
                                                                 new AllowanceTotalAmountType (),
                                                                 sDefaultCurrencyCode));
        // BT-108 Sum of charges on document level
        if (aSTSHMS.hasChargeTotalAmountEntries ())
          aUBLMonetaryTotal.setChargeTotalAmount (copyAmount (aSTSHMS.getChargeTotalAmountAtIndex (0),
                                                              new ChargeTotalAmountType (),
                                                              sDefaultCurrencyCode));
        // BT-113 Paid amount
        if (aSTSHMS.hasTotalPrepaidAmountEntries ())
          aUBLMonetaryTotal.setPrepaidAmount (copyAmount (aSTSHMS.getTotalPrepaidAmountAtIndex (0),
                                                          new PrepaidAmountType (),
                                                          sDefaultCurrencyCode));
        // BT-114 Rounding amount
        if (aSTSHMS.hasRoundingAmountEntries ())
        {
          // Work around
          // https://github.com/ConnectingEurope/eInvoicing-EN16931/issues/242
          // Fixed in release 1.3.4 of EN rules, but check left in for
          // compatibility
          if (BigHelper.isNE0 (aSTSHMS.getRoundingAmountAtIndex (0).getValue ()))
            aUBLMonetaryTotal.setPayableRoundingAmount (copyAmount (aSTSHMS.getRoundingAmountAtIndex (0),
                                                                    new PayableRoundingAmountType (),
                                                                    sDefaultCurrencyCode));
        }
        // BT-115 Amount due for payment
        if (aSTSHMS.hasDuePayableAmountEntries ())
          aUBLMonetaryTotal.setPayableAmount (copyAmount (aSTSHMS.getDuePayableAmountAtIndex (0),
                                                          new PayableAmountType (),
                                                          sDefaultCurrencyCode));
      }
      aUBLCreditNote.setLegalMonetaryTotal (aUBLMonetaryTotal);
    }

    // BG-25 CREDIT NOTE LINE
    for (final SupplyChainTradeLineItemType aLineItem : aSCTT.getIncludedSupplyChainTradeLineItem ())
    {
      final CreditNoteLineType aUBLCreditNoteLine = new CreditNoteLineType ();

      final DocumentLineDocumentType aDLD = aLineItem.getAssociatedDocumentLineDocument ();
      aUBLCreditNoteLine.setID (_copyID (aDLD.getLineID ()));

      // Note
      for (final un.unece.uncefact.data.standard.cii.d25a.rabie.NoteType aLineNote : aDLD.getIncludedNote ())
        ifNotNull (_copyLineNote (aLineNote), aUBLCreditNoteLine::addNote);

      // Line extension amount
      boolean bLineExtensionAmountIsNegative = false;
      final LineTradeSettlementType aLineSettlement = aLineItem.getSpecifiedLineTradeSettlement ();
      final TradeSettlementLineMonetarySummationType aSTSLMS = aLineSettlement.getSpecifiedTradeSettlementLineMonetarySummation ();
      if (aSTSLMS != null)
      {
        if (aSTSLMS.hasLineTotalAmountEntries ())
        {
          aUBLCreditNoteLine.setLineExtensionAmount (copyAmount (aSTSLMS.getLineTotalAmountAtIndex (0),
                                                                 new LineExtensionAmountType (),
                                                                 sDefaultCurrencyCode));
          if (isLT0Strict (aUBLCreditNoteLine.getLineExtensionAmountValue ()))
            bLineExtensionAmountIsNegative = true;
        }
      }

      // CreditNoted quantity
      final LineTradeDeliveryType aLineDelivery = aLineItem.getSpecifiedLineTradeDelivery ();
      if (aLineDelivery != null)
      {
        final QuantityType aBilledQuantity = aLineDelivery.getBilledQuantity ();
        if (aBilledQuantity != null)
        {
          aUBLCreditNoteLine.setCreditedQuantity (copyQuantity (aBilledQuantity, new CreditedQuantityType ()));
        }
      }

      // Accounting cost
      if (aLineSettlement.hasReceivableSpecifiedTradeAccountingAccountEntries ())
      {
        final TradeAccountingAccountType aLineAA = aLineSettlement.getReceivableSpecifiedTradeAccountingAccountAtIndex (0);
        aUBLCreditNoteLine.setAccountingCost (aLineAA.getIDValue ());
      }

      // CreditNote period
      final SpecifiedPeriodType aLineBillingPeriod = aLineSettlement.getBillingSpecifiedPeriod ();
      if (aLineBillingPeriod != null)
      {
        final PeriodType aUBLLinePeriod = new PeriodType ();

        final DateTimeType aStartDT = aLineBillingPeriod.getStartDateTime ();
        if (aStartDT != null)
          aUBLLinePeriod.setStartDate (parseDate (aStartDT.getDateTimeString (), aErrorList));

        final DateTimeType aEndDT = aLineBillingPeriod.getEndDateTime ();
        if (aEndDT != null)
          aUBLLinePeriod.setEndDate (parseDate (aEndDT.getDateTimeString (), aErrorList));

        if (aUBLLinePeriod.getStartDate () != null || aUBLLinePeriod.getEndDate () != null)
          aUBLCreditNoteLine.addInvoicePeriod (aUBLLinePeriod);
      }

      // BT-132 Referenced purchase order line reference + BT-188 Invoice line purchase order
      // reference + BT-200/BT-201 Invoice line sales order reference (new in EN 16931:2026)
      final LineTradeAgreementType aLineAgreement = aLineItem.getSpecifiedLineTradeAgreement ();
      if (aLineAgreement != null)
      {
        final ReferencedDocumentType aBuyerOrderReference = aLineAgreement.getBuyerOrderReferencedDocument ();
        final ReferencedDocumentType aSellerOrderReference = aLineAgreement.getSellerOrderReferencedDocument ();
        final String sBuyerOrderID = aBuyerOrderReference == null ? null
                                                                  : aBuyerOrderReference.getIssuerAssignedIDValue ();
        final String sSellerOrderID = aSellerOrderReference == null ? null
                                                                    : aSellerOrderReference.getIssuerAssignedIDValue ();
        final boolean bHasBuyerOrderRef = aBuyerOrderReference != null &&
                                          (StringHelper.isNotEmpty (aBuyerOrderReference.getLineIDValue ()) ||
                                           StringHelper.isNotEmpty (sBuyerOrderID));
        final boolean bHasSellerOrderRef = aSellerOrderReference != null &&
                                           (StringHelper.isNotEmpty (aSellerOrderReference.getLineIDValue ()) ||
                                            StringHelper.isNotEmpty (sSellerOrderID));
        if (bHasBuyerOrderRef || bHasSellerOrderRef)
        {
          final OrderLineReferenceType aUBLOrderLineReference = new OrderLineReferenceType ();
          // BT-132
          if (aBuyerOrderReference != null)
            aUBLOrderLineReference.setLineID (copyID (aBuyerOrderReference.getLineID (), new LineIDType ()));
          // cbc:LineID is mandatory in UBL. A line that carries only a sales order reference -
          // BT-200 and BT-201 without BT-132 - would otherwise produce a schema invalid
          // cac:OrderLineReference that starts with cbc:SalesOrderLineID.
          if (StringHelper.isEmpty (aUBLOrderLineReference.getLineIDValue ()))
            aUBLOrderLineReference.setLineID (EN16931CodeLists.MISSING_VALUE_PLACEHOLDER);
          // BT-201 Invoice line sales order line reference - new in EN 16931:2026
          if (aSellerOrderReference != null)
            ifNotEmpty (aSellerOrderReference.getLineIDValue (), aUBLOrderLineReference::setSalesOrderLineID);

          // BT-188 Invoice line purchase order reference + BT-200 Invoice line sales order
          // reference - both new in EN 16931:2026
          if (StringHelper.isNotEmpty (sBuyerOrderID) || StringHelper.isNotEmpty (sSellerOrderID))
          {
            final OrderReferenceType aUBLOrderRef = new OrderReferenceType ();
            // cbc:ID is mandatory in UBL
            aUBLOrderRef.setID (StringHelper.isNotEmpty (sBuyerOrderID) ? sBuyerOrderID : getDefaultOrderRefID ());
            ifNotEmpty (sSellerOrderID, aUBLOrderRef::setSalesOrderID);
            aUBLOrderLineReference.setOrderReference (aUBLOrderRef);
          }
          aUBLCreditNoteLine.addOrderLineReference (aUBLOrderLineReference);
        }
      }

      // BT-189/BT-190 despatch advice, BT-191/BT-192 receiving advice and BT-198/BT-199 delivery
      // note references at line level - all new in EN 16931:2026
      {
        final LineTradeDeliveryType aRefLineDelivery = aLineItem.getSpecifiedLineTradeDelivery ();
        if (aRefLineDelivery != null)
        {
          // BT-189 + BT-190
          ifNotNull (_toLineReference (aRefLineDelivery.getDespatchAdviceReferencedDocument ()),
                     aUBLCreditNoteLine::addDespatchLineReference);
          // BT-191 + BT-192
          ifNotNull (_toLineReference (aRefLineDelivery.getReceivingAdviceReferencedDocument ()),
                     aUBLCreditNoteLine::addReceiptLineReference);

          // BG-37 INVOICE LINE DELIVERY INFORMATION + BG-38 INVOICE LINE DELIVER TO ADDRESS
          // (new in EN 16931:2026), plus BT-198/BT-199 which UBL nests in the same cac:Delivery
          final DeliveryType aUBLDelivery = new DeliveryType ();

          // BT-198 Invoice line delivery note reference
          final ReferencedDocumentType aDeliveryNote = aRefLineDelivery.getDeliveryNoteReferencedDocument ();
          if (aDeliveryNote != null)
          {
            ifNotNull (_toDocumentReference (aDeliveryNote.getIssuerAssignedIDValue ()),
                       aUBLDelivery::addDeliveryNoteDocumentReference);
            // BT-199 Invoice line delivery note line reference
            if (StringHelper.isNotEmpty (aDeliveryNote.getLineIDValue ()))
            {
              final LineReferenceType aUBLLineRef = new LineReferenceType ();
              aUBLLineRef.setLineID (aDeliveryNote.getLineIDValue ());
              aUBLDelivery.addDeliveryNoteLineReference (aUBLLineRef);
            }
          }

          // BT-187 Invoice line actual delivery date
          if (aRefLineDelivery.getActualDeliverySupplyChainEvent () != null &&
              aRefLineDelivery.getActualDeliverySupplyChainEvent ().getOccurrenceDateTime () != null)
            ifNotNull (parseDate (aRefLineDelivery.getActualDeliverySupplyChainEvent ()
                                                  .getOccurrenceDateTime ()
                                                  .getDateTimeString (), aErrorList),
                       aUBLDelivery::setActualDeliveryDate);

          final TradePartyType aLineShipTo = aRefLineDelivery.getShipToTradeParty ();
          if (aLineShipTo != null)
          {
            // BT-185 Invoice line deliver to party name
            if (StringHelper.isNotEmpty (aLineShipTo.getNameValue ()))
            {
              final PartyType aUBLDeliveryParty = new PartyType ();
              final PartyNameType aUBLPartyName = new PartyNameType ();
              aUBLPartyName.setName (aLineShipTo.getNameValue ());
              aUBLDeliveryParty.addPartyName (aUBLPartyName);
              aUBLDelivery.setDeliveryParty (aUBLDeliveryParty);
            }

            final oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_25.LocationType aUBLLocation = new oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_25.LocationType ();
            // BT-186 + BT-186-1 Invoice line deliver to location identifier
            ifNotNull (_extractFirstPartyID (aLineShipTo), aUBLLocation::setID);
            // BG-38 INVOICE LINE DELIVER TO ADDRESS (BT-203 to BT-209)
            if (aLineShipTo.getPostalTradeAddress () != null)
              aUBLLocation.setAddress (_convertPostalAddress (aLineShipTo.getPostalTradeAddress ()));

            if (aUBLLocation.getID () != null || aUBLLocation.getAddress () != null)
              aUBLDelivery.setDeliveryLocation (aUBLLocation);
          }

          if (aUBLDelivery.hasDeliveryNoteDocumentReferenceEntries () ||
              aUBLDelivery.hasDeliveryNoteLineReferenceEntries () ||
              aUBLDelivery.getActualDeliveryDate () != null ||
              aUBLDelivery.getDeliveryParty () != null ||
              aUBLDelivery.getDeliveryLocation () != null)
            aUBLCreditNoteLine.addDelivery (aUBLDelivery);
        }
      }

      // BG-39 LINE-LEVEL PRECEDING INVOICE REFERENCE (BT-217/BT-218/BT-219/BT-220)
      // New in EN 16931:2026
      {
        final LineTradeSettlementType aRefLineSettlement = aLineItem.getSpecifiedLineTradeSettlement ();
        if (aRefLineSettlement != null)
          for (final ReferencedDocumentType aRD : aRefLineSettlement.getInvoiceReferencedDocument ())
          {
            // BT-217 Line-level preceding invoice reference - mandatory within BG-39
            if (StringHelper.isEmpty (aRD.getIssuerAssignedIDValue ()))
              continue;

            final DocumentReferenceType aUBLDocRef = new DocumentReferenceType ();
            aUBLDocRef.setID (aRD.getIssuerAssignedIDValue ());
            // BT-218 Line-level preceding invoice issue date.
            // The source document named cbc:IssueTime, which is an xs:time and cannot hold a date.
            // Corrected to cbc:IssueDate, consistent with BT-26 at header level - see finding 7 in
            // docs/en16931-2026-syntax.md.
            if (aRD.getFormattedIssueDateTime () != null)
              ifNotNull (parseDate (aRD.getFormattedIssueDateTime ().getDateTimeString (), aErrorList),
                         aUBLDocRef::setIssueDate);
            // BT-219 Line-level preceding invoice type code
            ifNotEmpty (aRD.getTypeCodeValue (), aUBLDocRef::setDocumentTypeCode);

            final BillingReferenceType aUBLBillingRef = new BillingReferenceType ();
            aUBLBillingRef.setInvoiceDocumentReference (aUBLDocRef);
            // BT-220 Line-level preceding invoice line reference
            if (StringHelper.isNotEmpty (aRD.getLineIDValue ()))
            {
              final BillingReferenceLineType aUBLBillingRefLine = new BillingReferenceLineType ();
              aUBLBillingRefLine.setID (aRD.getLineIDValue ());
              aUBLBillingRef.addBillingReferenceLine (aUBLBillingRefLine);
            }
            aUBLCreditNoteLine.addBillingReference (aUBLBillingRef);
          }
      }

      // BT-128/BT-128-1 Invoice line object identifier
      // EN 16931 only defines TypeCode="130" at line level. We don't filter here
      // because _convertDocumentReference already propagates TypeCode as
      // DocumentTypeCode, and dropping unknown type codes would silently lose data.
      for (final ReferencedDocumentType aLineReferencedDocument : aLineSettlement.getAdditionalReferencedDocument ())
      {
        final DocumentReferenceType aUBLDocRef = _convertDocumentReference (aLineReferencedDocument, aErrorList);
        if (aUBLDocRef != null)
          aUBLCreditNoteLine.addDocumentReference (aUBLDocRef);
      }

      // BG-27 INVOICE LINE ALLOWANCES / BG-28 INVOICE LINE CHARGES
      for (final TradeAllowanceChargeType aLineAllowanceCharge : aLineSettlement.getSpecifiedTradeAllowanceCharge ())
      {
        ETriState eIsCharge = ETriState.UNDEFINED;
        if (aLineAllowanceCharge.getChargeIndicator () != null)
          eIsCharge = parseIndicator (aLineAllowanceCharge.getChargeIndicator (), aErrorList);
        else
          aErrorList.add (buildError (new String [] { "CrossIndustryCreditNote",
                                                      "SupplyChainTradeTransaction",
                                                      "IncludedSupplyChainTradeLineItem",
                                                      "SpecifiedLineTradeSettlement",
                                                      "SpecifiedTradeAllowanceCharge" },
                                      "Failed to determine if SpecifiedTradeAllowanceCharge is an Allowance or a Charge"));
        if (eIsCharge.isDefined ())
        {
          final AllowanceChargeType aUBLLineAllowanceCharge = new AllowanceChargeType ();
          aUBLLineAllowanceCharge.setChargeIndicator (eIsCharge.getAsBooleanValue ());
          _copyAllowanceCharge (aLineAllowanceCharge, aUBLLineAllowanceCharge, sDefaultCurrencyCode);
          aUBLCreditNoteLine.addAllowanceCharge (aUBLLineAllowanceCharge);
        }
      }

      // BG-31 ITEM INFORMATION
      final ItemType aUBLItem = new ItemType ();
      final TradeProductType aLineProduct = aLineItem.getSpecifiedTradeProduct ();
      if (aLineProduct != null)
      {
        // BT-154 Item description
        // CII D25A: Description is a 0..n element
        for (final TextType aDescription : aLineProduct.getDescription ())
          ifNotNull (copyName (aDescription, new DescriptionType ()), aUBLItem::addDescription);

        // BT-153 Item name
        if (aLineProduct.hasNameEntries ())
          ifNotNull (copyName (aLineProduct.getNameAtIndex (0), new NameType ()), aUBLItem::addName);

        // BT-156 Item Buyer's identifier
        final IDType aBuyerAssignedID = aLineProduct.getBuyerAssignedID ();
        if (aBuyerAssignedID != null)
        {
          final ItemIdentificationType aUBLID = new ItemIdentificationType ();
          aUBLID.setID (_copyID (aBuyerAssignedID));
          if (StringHelper.isNotEmpty (aUBLID.getIDValue ()))
            aUBLItem.setBuyersItemIdentification (aUBLID);
        }

        // BT-155 Item Seller's identifier
        final IDType aSellerAssignedID = aLineProduct.getSellerAssignedID ();
        if (aSellerAssignedID != null)
        {
          final ItemIdentificationType aUBLID = new ItemIdentificationType ();
          aUBLID.setID (_copyID (aSellerAssignedID));
          if (StringHelper.isNotEmpty (aUBLID.getIDValue ()))
            aUBLItem.setSellersItemIdentification (aUBLID);
        }

        // BT-157/BT-157-1 Item standard identifier
        final IDType aGlobalID = aLineProduct.getGlobalID ();
        if (aGlobalID != null)
        {
          final ItemIdentificationType aUBLID = new ItemIdentificationType ();
          aUBLID.setID (_copyID (aGlobalID));
          if (StringHelper.isNotEmpty (aUBLID.getIDValue ()))
            aUBLItem.setStandardItemIdentification (aUBLID);
        }

        // BT-159 Item country of origin
        final TradeCountryType aOriginCountry = aLineProduct.getOriginTradeCountry ();
        if (aOriginCountry != null)
        {
          final CountryType aUBLCountry = new CountryType ();
          aUBLCountry.setIdentificationCode (aOriginCountry.getIDValue ());
          if (aOriginCountry.hasNameEntries ())
            aUBLCountry.setName (copyName (aOriginCountry.getNameAtIndex (0), new NameType ()));
          aUBLItem.setOriginCountry (aUBLCountry);
        }

        // BT-158/BT-158-1/BT-158-2 Item classification identifier
        for (final ProductClassificationType aLineProductClassification : aLineProduct.getDesignatedProductClassification ())
        {
          final CodeType aClassCode = aLineProductClassification.getClassCode ();
          if (aClassCode != null)
          {
            final CommodityClassificationType aUBLCommodityClassification = new CommodityClassificationType ();
            aUBLCommodityClassification.setItemClassificationCode (copyCode (aClassCode,
                                                                             new ItemClassificationCodeType ()));
            if (aUBLCommodityClassification.getItemClassificationCode () != null)
              aUBLItem.addCommodityClassification (aUBLCommodityClassification);
          }
        }
      }

      // BG-30 LINE VAT INFORMATION (BT-151/BT-151-1/BT-152)
      for (final TradeTaxType aTradeTax : aLineSettlement.getApplicableTradeTax ())
      {
        final TaxCategoryType aUBLTaxCategory = new TaxCategoryType ();
        aUBLTaxCategory.setID (aTradeTax.getCategoryCodeValue ());
        if (aTradeTax.getRateApplicablePercentValue () != null)
          aUBLTaxCategory.setPercent (BigHelper.getWithoutTrailingZeroes (aTradeTax.getRateApplicablePercentValue ()));

        // BT-194 Invoiced item exemption reason text - new in EN 16931:2026
        ifNotEmpty (aTradeTax.getExemptionReasonValue (),
                    x -> aUBLTaxCategory.addTaxExemptionReason (new TaxExemptionReasonType (x)));
        // BT-195 Invoiced item VAT exemption reason and specification code - new in EN 16931:2026
        ifNotEmpty (aTradeTax.getExemptionReasonCodeValue (), aUBLTaxCategory::setTaxExemptionReasonCode);
        // BT-196 Goods/services code - new in EN 16931:2026
        ifNotEmpty (aTradeTax.getSupplyTypeCodeValue (), aUBLTaxCategory::setSupplyTypeCode);

        final TaxSchemeType aUBLTaxScheme = new TaxSchemeType ();
        aUBLTaxScheme.setID (getVATScheme ());
        aUBLTaxCategory.setTaxScheme (aUBLTaxScheme);
        aUBLItem.addClassifiedTaxCategory (aUBLTaxCategory);
      }

      if (aLineProduct != null)
      {
        // BG-32 ITEM ATTRIBUTES (BT-160/BT-161)
        for (final ProductCharacteristicType aAPC : aLineProduct.getApplicableProductCharacteristic ())
          if (aAPC.hasDescriptionEntries ())
          {
            final ItemPropertyType aUBLAdditionalItem = new ItemPropertyType ();
            // BT-160 Item attribute name
            aUBLAdditionalItem.setName (copyName (aAPC.getDescriptionAtIndex (0), new NameType ()));
            // BT-211 Item attribute code - new in EN 16931:2026
            ifNotEmpty (aAPC.getTypeCodeValue (), aUBLAdditionalItem::setNameCode);
            // BT-161a Item attribute value as text
            if (aAPC.hasValueEntries ())
              aUBLAdditionalItem.setValue (aAPC.getValueAtIndex (0).getValue ());
            else
              // BT-161b Item attribute value as a measure, with BT-212 as its unit of measure.
              // Rule CII-SR-504 allows exactly one of the two.
              if (aAPC.getValueMeasure () != null && aAPC.getValueMeasure ().getValue () != null)
              {
                final ValueQuantityType aUBLValueQuantity = new ValueQuantityType ();
                aUBLValueQuantity.setValue (aAPC.getValueMeasure ().getValue ());
                // BT-212
                aUBLValueQuantity.setUnitCode (aAPC.getValueMeasure ().getUnitCode ());
                aUBLAdditionalItem.setValueQuantity (aUBLValueQuantity);
              }
            if (aUBLAdditionalItem.getName () != null)
              aUBLItem.addAdditionalItemProperty (aUBLAdditionalItem);
          }
      }

      final PriceType aUBLPrice = new PriceType ();
      boolean bUsePrice = false;

      final AllowanceChargeType aUBLPriceAllowanceCharge = new AllowanceChargeType ();
      aUBLPriceAllowanceCharge.setChargeIndicator (false);
      aUBLPrice.addAllowanceCharge (aUBLPriceAllowanceCharge);
      boolean bUsePriceAC = false;

      if (aLineAgreement != null)
      {
        String sBT150 = null;
        final TradePriceType aGPPTP = aLineAgreement.getGrossPriceProductTradePrice ();
        if (aGPPTP != null)
        {
          if (aGPPTP.hasAppliedTradeAllowanceChargeEntries ())
          {
            // BT-147 Item Price Discount with BT-147-1 the discount indicator (optional)
            final var aTAC = aGPPTP.getAppliedTradeAllowanceChargeAtIndex (0);
            if (aTAC.hasActualAmountEntries ())
            {
              final AmountType aBT147 = aTAC.getActualAmountAtIndex (0);
              if (aBT147 != null)
              {
                aUBLPriceAllowanceCharge.setAmount (copyAmount (aBT147,
                                                                new oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_25.AmountType (),
                                                                sDefaultCurrencyCode));
                bUsePriceAC = aUBLPriceAllowanceCharge.getAmount () != null;
              }
            }
          }
          if (aGPPTP.hasChargeAmountEntries ())
          {
            // BT-148 Item Gross Price with BT-148-1 the discount indicator (optional)
            final AmountType aBT148 = aGPPTP.getChargeAmountAtIndex (0);
            if (aBT148 != null)
            {
              aUBLPriceAllowanceCharge.setBaseAmount (copyAmount (aBT148, new BaseAmountType (), sDefaultCurrencyCode));
              if (!bUsePriceAC)
              {
                // Make sure the AC gets printed
                // Set "0" discount
                aUBLPriceAllowanceCharge.setAmount (BigDecimal.ZERO).setCurrencyID (sDefaultCurrencyCode);
                bUsePriceAC = true;
              }
            }
          }
          if (aGPPTP.getBasisQuantity () != null)
          {
            // BT-150 Item Price Base Quantity Unit of Measure Code
            sBT150 = aGPPTP.getBasisQuantity ().getUnitCode ();
          }
        }
        final TradePriceType aNPPTP = aLineAgreement.getNetPriceProductTradePrice ();
        if (aNPPTP != null)
        {
          if (aNPPTP.hasChargeAmountEntries ())
          {
            // BT-146 Item Net Price (mandatory)
            aUBLPrice.setPriceAmount (copyAmount (aNPPTP.getChargeAmountAtIndex (0),
                                                  new PriceAmountType (),
                                                  sDefaultCurrencyCode));
            // Only use the price if BT-146 is present
            bUsePrice = aUBLPrice.getPriceAmount () != null;
          }

          // Prefer gross over net
          // BT-149 Item Price Base Quantity (optional)
          var aBT149 = aGPPTP != null ? aGPPTP.getBasisQuantity () : null;
          if (aBT149 == null)
            aBT149 = aNPPTP.getBasisQuantity ();

          if (aBT149 != null)
          {
            // BT-149 Item Price Base Quantity (optional)
            aUBLPrice.setBaseQuantity (copyQuantity (aBT149, new BaseQuantityType ()));
            // BT-150 prefer gross unitCode, fall back to net unitCode
            if (aUBLPrice.getBaseQuantity () != null)
            {
              if (sBT150 != null)
                aUBLPrice.getBaseQuantity ().setUnitCode (sBT150);
              else
                if (aNPPTP.getBasisQuantity () != null)
                  aUBLPrice.getBaseQuantity ().setUnitCode (aNPPTP.getBasisQuantity ().getUnitCode ());
            }
          }
        }
      }

      if (aUBLCreditNoteLine.getCreditedQuantityValue () != null)
        swapQuantityAndPriceIfNeeded (bLineExtensionAmountIsNegative,
                                      aUBLCreditNoteLine.getCreditedQuantityValue (),
                                      aUBLCreditNoteLine::setCreditedQuantity,
                                      bUsePrice ? aUBLPrice.getPriceAmountValue () : null,
                                      bUsePrice ? aUBLPrice::setPriceAmount : null,
                                      aErrorList);

      if (bUsePrice)
      {
        if (!bUsePriceAC)
          aUBLPrice.setAllowanceCharge (null);
        aUBLCreditNoteLine.setPrice (aUBLPrice);
      }

      aUBLCreditNoteLine.setItem (aUBLItem);

      aUBLCreditNote.addCreditNoteLine (aUBLCreditNoteLine);
    }

    return aUBLCreditNote;
  }

  @Override
  @Nullable
  public Serializable convertCIItoUBL (@NonNull final CrossIndustryInvoiceType aCIIInvoice,
                                       @NonNull final ErrorList aErrorList)
  {
    ValueEnforcer.notNull (aCIIInvoice, "CIIInvoice");
    ValueEnforcer.notNull (aErrorList, "ErrorList");

    return switch (getUBLCreationMode ())
    {
      case AUTOMATIC ->
      {
        final ETriState eIsInvoice = isInvoiceType (aCIIInvoice, aErrorList);
        // Default to invoice
        yield eIsInvoice.getAsBooleanValue (true) ? convertToInvoice (aCIIInvoice, aErrorList)
                                                  : convertToCreditNote (aCIIInvoice, aErrorList);
      }
      case INVOICE -> convertToInvoice (aCIIInvoice, aErrorList);
      case CREDIT_NOTE -> convertToCreditNote (aCIIInvoice, aErrorList);
    };
  }
}
