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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.Serializable;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.cii.d16b.CIID16BCrossIndustryInvoiceTypeMarshaller;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.en16931.cii2ubl.MockSettings;
import com.helger.io.file.FilenameHelper;
import com.helger.io.resource.FileSystemResource;
import com.helger.jaxb.GenericJAXBMarshaller;
import com.helger.phive.api.execute.ValidationExecutionManager;
import com.helger.phive.api.result.ValidationResult;
import com.helger.phive.api.result.ValidationResultList;
import com.helger.phive.api.validity.IValidityDeterminator;
import com.helger.phive.xml.source.ValidationSourceXML;
import com.helger.ubl21.UBL21Marshaller;

import oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_21.PaymentMeansType;
import oasis.names.specification.ubl.schema.xsd.creditnote_21.CreditNoteType;
import oasis.names.specification.ubl.schema.xsd.invoice_21.InvoiceType;
import un.unece.uncefact.data.standard.crossindustryinvoice._100.CrossIndustryInvoiceType;
import un.unece.uncefact.data.standard.reusableaggregatebusinessinformationentity._100.CreditorFinancialAccountType;
import un.unece.uncefact.data.standard.reusableaggregatebusinessinformationentity._100.HeaderTradeAgreementType;
import un.unece.uncefact.data.standard.reusableaggregatebusinessinformationentity._100.HeaderTradeDeliveryType;
import un.unece.uncefact.data.standard.reusableaggregatebusinessinformationentity._100.HeaderTradeSettlementType;
import un.unece.uncefact.data.standard.reusableaggregatebusinessinformationentity._100.SupplyChainTradeTransactionType;
import un.unece.uncefact.data.standard.reusableaggregatebusinessinformationentity._100.TradeSettlementFinancialCardType;
import un.unece.uncefact.data.standard.reusableaggregatebusinessinformationentity._100.TradeSettlementPaymentMeansType;
import un.unece.uncefact.data.standard.unqualifieddatatype._100.IDType;

/**
 * Test class for class {@link CIID16BToUBL21Converter}.
 *
 * @author Philip Helger
 */
public final class CIID16BToUBL21ConverterTest
{
  private static final Logger LOGGER = LoggerFactory.getLogger (CIID16BToUBL21ConverterTest.class);

  @Test
  public void testConvertAndValidateAll ()
  {
    final String sBasePath = MockSettings.getBaseDir ().getAbsolutePath ();
    for (final File aFile : MockSettings.getAllTestFiles ())
    {
      LOGGER.info ("Converting " + aFile.toString () + " to UBL 2.1");
      assertTrue ("Not existing: " + aFile.getAbsolutePath (), aFile.exists ());

      // Main conversion
      final ErrorList aErrorList = new ErrorList ();
      final Serializable aInvoice = new CIID16BToUBL21Converter ().convertCIItoUBL (aFile, aErrorList);
      assertTrue ("Errors: " + aErrorList.toString (), aErrorList.containsNoError ());
      assertNotNull (aInvoice);

      final File aDestFile = new File ("generated/toubl21/" +
                                       aFile.getParentFile ().getAbsolutePath ().substring (sBasePath.length ()),
                                       FilenameHelper.getBaseName (aFile.getName ()) + "-ubl.xml");
      final ValidationResultList aResultList;

      if (aInvoice instanceof final InvoiceType aUBLInvoice)
      {
        // Check UBL XSD scheme
        final GenericJAXBMarshaller <InvoiceType> aWriter = UBL21Marshaller.invoice ().setFormattedOutput (true);
        aWriter.write (aUBLInvoice, aDestFile);

        // Validate against EN16931 validation rules
        aResultList = ValidationExecutionManager.executeValidation (IValidityDeterminator.createDefault (),
                                                                    MockSettings.VES_REGISTRY.getOfID (MockSettings.VID_INVOICE),
                                                                    ValidationSourceXML.create (new FileSystemResource (aDestFile)));
      }
      else
      {
        final CreditNoteType aUBLInvoice = (CreditNoteType) aInvoice;

        // Check UBL XSD scheme
        final GenericJAXBMarshaller <CreditNoteType> aWriter = UBL21Marshaller.creditNote ().setFormattedOutput (true);
        aWriter.write (aUBLInvoice, aDestFile);

        // Validate against EN16931 validation rules
        aResultList = ValidationExecutionManager.executeValidation (IValidityDeterminator.createDefault (),
                                                                    MockSettings.VES_REGISTRY.getOfID (MockSettings.VID_CREDIT_NOTE),
                                                                    ValidationSourceXML.create (new FileSystemResource (aDestFile)));
      }

      assertNotNull (aResultList);

      // Check that no errors (but maybe warnings) are contained
      for (final ValidationResult aResult : aResultList)
      {
        assertTrue ("Errors: " + aResult.getErrorList ().toString (), aResult.getErrorList ().isEmpty ());
      }
    }
  }

  @Nullable
  private static Serializable _convert (@NonNull final CrossIndustryInvoiceType aInvoice)
  {
    return new CIID16BToUBL21Converter ().convertCIItoUBL (aInvoice, new ErrorList ());
  }

  @Test
  public void testConvertCreepy ()
  {
    final CrossIndustryInvoiceType aInvoice = new CrossIndustryInvoiceType ();
    assertNull (_convert (aInvoice));

    final SupplyChainTradeTransactionType aSCTTT = new SupplyChainTradeTransactionType ();
    aInvoice.setSupplyChainTradeTransaction (aSCTTT);
    assertNull (_convert (aInvoice));

    final HeaderTradeAgreementType aHeaderAgreement = new HeaderTradeAgreementType ();
    aSCTTT.setApplicableHeaderTradeAgreement (aHeaderAgreement);
    assertNull (_convert (aInvoice));

    final HeaderTradeDeliveryType aHeaderDelivery = new HeaderTradeDeliveryType ();
    aSCTTT.setApplicableHeaderTradeDelivery (aHeaderDelivery);
    assertNull (_convert (aInvoice));

    final HeaderTradeSettlementType aHeaderSettlement = new HeaderTradeSettlementType ();
    aSCTTT.setApplicableHeaderTradeSettlement (aHeaderSettlement);
    // First version working
    assertNotNull (_convert (aInvoice));
  }

  @Test
  public void testPayeeAccountWithOtherPaymentMeansCode ()
  {
    // The KoSIT XRechnung test suite has BT-84 to BT-86 with BT-81 "1" (Instrument not defined)
    final CrossIndustryInvoiceType aCII = new CIID16BCrossIndustryInvoiceTypeMarshaller ().read (new File ("src/test/resources/external/cii/xrechnung/3.0.2/01.21a-INVOICE_uncefact.xml"));
    assertNotNull (aCII);
    final CreditorFinancialAccountType aCIIAccount = aCII.getSupplyChainTradeTransaction ()
                                                         .getApplicableHeaderTradeSettlement ()
                                                         .getSpecifiedTradeSettlementPaymentMeansAtIndex (0)
                                                         .getPayeePartyCreditorFinancialAccount ();
    assertNotNull (aCIIAccount);

    ErrorList aErrorList = new ErrorList ();
    InvoiceType aUBL = new CIID16BToUBL21Converter ().convertToInvoice (aCII, aErrorList);
    assertNotNull (aUBL);
    assertTrue (aErrorList.toString (), aErrorList.containsNoError ());

    PaymentMeansType aPM = aUBL.getPaymentMeansAtIndex (0);
    assertEquals ("1", aPM.getPaymentMeansCodeValue ());
    assertNotNull (aPM.getPayeeFinancialAccount ());
    assertEquals ("DE54500800000192632400", aPM.getPayeeFinancialAccount ().getIDValue ());
    assertEquals ("Mustermann GmbH", aPM.getPayeeFinancialAccount ().getNameValue ());
    assertEquals ("DRESDEFFXXX", aPM.getPayeeFinancialAccount ().getFinancialInstitutionBranch ().getIDValue ());

    // Without an identifier it is no BT-84 - only required for the credit transfer codes
    aCIIAccount.setIBANID ((IDType) null);
    aErrorList = new ErrorList ();
    aUBL = new CIID16BToUBL21Converter ().convertToInvoice (aCII, aErrorList);
    assertNotNull (aUBL);
    aPM = aUBL.getPaymentMeansAtIndex (0);
    assertEquals ("1", aPM.getPaymentMeansCodeValue ());
    assertNull (aPM.getPayeeFinancialAccount ());
  }

  @Test
  public void testPaymentCardWithAllCardCodes ()
  {
    // 48 = Bank card, 54 = Credit card, 55 = Debit card - see XRechnung BR-DE-24-a
    for (final String sCode : new String [] { "48", "54", "55" })
    {
      final CrossIndustryInvoiceType aCII = new CIID16BCrossIndustryInvoiceTypeMarshaller ().read (new File ("src/test/resources/external/cii/xrechnung/3.0.2/01.01a-INVOICE_uncefact.xml"));
      assertNotNull (aCII);
      final TradeSettlementPaymentMeansType aCIIPM = aCII.getSupplyChainTradeTransaction ()
                                                         .getApplicableHeaderTradeSettlement ()
                                                         .getSpecifiedTradeSettlementPaymentMeansAtIndex (0);
      aCIIPM.setTypeCode (sCode);
      aCIIPM.setPayeePartyCreditorFinancialAccount (null);
      aCIIPM.setPayeeSpecifiedCreditorFinancialInstitution (null);
      final TradeSettlementFinancialCardType aCard = new TradeSettlementFinancialCardType ();
      aCard.setID ("41234");
      aCard.setCardholderName ("Card Holder");
      aCIIPM.setApplicableTradeSettlementFinancialCard (aCard);

      final ErrorList aErrorList = new ErrorList ();
      final InvoiceType aUBL = new CIID16BToUBL21Converter ().convertToInvoice (aCII, aErrorList);
      assertNotNull (aUBL);
      assertTrue (aErrorList.toString (), aErrorList.isEmpty ());

      final ValidationResultList aResultList = ValidationExecutionManager.executeValidation (IValidityDeterminator.createDefault (),
                                                                                             MockSettings.VES_REGISTRY.getOfID (MockSettings.VID_INVOICE),
                                                                                             ValidationSourceXML.create ("test",
                                                                                                                         UBL21Marshaller.invoice ()
                                                                                                                                        .getAsDocument (aUBL)));
      for (final ValidationResult aResult : aResultList)
        assertTrue (aResult.getErrorList ().toString (), aResult.getErrorList ().containsNoError ());

      final PaymentMeansType aPM = aUBL.getPaymentMeansAtIndex (0);
      assertEquals (sCode, aPM.getPaymentMeansCodeValue ());
      assertNotNull (sCode, aPM.getCardAccount ());
      assertEquals ("41234", aPM.getCardAccount ().getPrimaryAccountNumberIDValue ());
      assertEquals ("Card Holder", aPM.getCardAccount ().getHolderNameValue ());
    }
  }
}
