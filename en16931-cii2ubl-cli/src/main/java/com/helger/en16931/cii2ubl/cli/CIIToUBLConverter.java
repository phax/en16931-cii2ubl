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
package com.helger.en16931.cii2ubl.cli;

import java.io.File;
import java.io.IOException;
import java.io.Serializable;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.base.state.ESuccess;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.diagnostics.error.IError;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.base.string.StringHelper;
import com.helger.en16931.basics.EEN16931Edition;
import com.helger.en16931.cii2ubl.AbstractCIIToUBLConverterBase;
import com.helger.en16931.cii2ubl.CEn16931Cii2UblVersion;
import com.helger.en16931.cii2ubl.CIIToUBLDispatcher;
import com.helger.en16931.cii2ubl.EUBLCreationMode;
import com.helger.io.file.FileSystemIterator;
import com.helger.io.file.FileSystemRecursiveIterator;
import com.helger.io.file.FilenameHelper;
import com.helger.ubl21.UBL21Marshaller;
import com.helger.ubl25.UBL25Marshaller;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.ITypeConverter;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.TypeConversionException;

/**
 * Main command line client
 *
 * @author Philip Helger
 */
@NotThreadSafe
@Command (description = "CII to UBL Converter for EN 16931 invoices",
          name = "CIItoUBLConverter",
          mixinStandardHelpOptions = true,
          separator = " ")
public class CIIToUBLConverter implements Callable <Integer>
{
  private static final Logger LOGGER = LoggerFactory.getLogger (CIIToUBLConverter.class);

  /**
   * Resolves the value of the "--mode" option via the ID of {@link EUBLCreationMode}, so that
   * renaming an enum constant does not change the command line.
   */
  public static final class CreationModeConverter implements ITypeConverter <EUBLCreationMode>
  {
    public EUBLCreationMode convert (final String sValue)
    {
      final EUBLCreationMode eMode = EUBLCreationMode.getFromIDCaseInsensitiveOrNull (sValue);
      if (eMode == null)
        throw new TypeConversionException ("Invalid creation mode '" +
                                           sValue +
                                           "' - allowed values are " +
                                           new CreationModeCandidates ());
      return eMode;
    }
  }

  /**
   * The IDs of all {@link EUBLCreationMode} values, for the help text of the "--mode" option.
   */
  public static final class CreationModeCandidates extends CommonsArrayList <String>
  {
    public CreationModeCandidates ()
    {
      for (final EUBLCreationMode eMode : EUBLCreationMode.values ())
        add (eMode.getID ());
    }
  }

  @Option (names = "--en-version",
           paramLabel = "edition",
           description = "The EN 16931 edition to use: '2017' (CII D16B to UBL 2.1) or '2026' " +
                         "(CII D25A to UBL 2.5). If omitted, the edition is determined from BT-24 " +
                         "of each source file.")
  private String m_sENVersion;

  @Option (names = "--ubl",
           paramLabel = "version",
           description = "Deprecated alias for --en-version: '2.1' selects EN 16931:2017 and '2.5' " +
                         "selects EN 16931:2026. Prefer --en-version.")
  private String m_sUBLVersion;

  @Option (names = "--mode",
           paramLabel = "mode",
           defaultValue = "AUTOMATIC",
           converter = CreationModeConverter.class,
           completionCandidates = CreationModeCandidates.class,
           description = "Allowed values: ${COMPLETION-CANDIDATES} (default: '${DEFAULT-VALUE}')")
  private EUBLCreationMode m_eMode;

  @Option (names = { "-t", "--target" },
           paramLabel = "directory",
           defaultValue = ".",
           description = "The target directory for result output (default: '${DEFAULT-VALUE}')")
  private String m_sOutputDir;

  @Option (names = "--output-suffix",
           paramLabel = "filename part",
           defaultValue = "-ubl",
           description = "The suffix added to the output filename (default: '${DEFAULT-VALUE}')")
  private String m_sOutputFileSuffix;

  @Option (names = "--ubl-vatscheme",
           paramLabel = "vat scheme",
           defaultValue = AbstractCIIToUBLConverterBase.DEFAULT_VAT_SCHEME,
           description = "The UBL VAT scheme to be used (default: '${DEFAULT-VALUE}')")
  private String m_sVATScheme;

  @Option (names = "--ubl-customizationid", paramLabel = "ID", description = "The UBL customization ID to be used")
  private String m_sCustomizationID;

  @Option (names = "--ubl-profileid", paramLabel = "ID", description = "The UBL profile ID to be used")
  private String m_sProfileID;

  @Option (names = "--ubl-cardaccountnetworkid",
           paramLabel = "ID",
           defaultValue = AbstractCIIToUBLConverterBase.DEFAULT_CARD_ACCOUNT_NETWORK_ID,
           description = "The UBL CardAccount network ID to be used (default: '${DEFAULT-VALUE}')")
  private String m_sCardAccountNetworkID;

  @Option (names = "--ubl-defaultorderrefid",
           paramLabel = "ID",
           defaultValue = AbstractCIIToUBLConverterBase.DEFAULT_ORDER_REF_ID,
           description = "The UBL default order reference ID to be used (default: '${DEFAULT-VALUE}')")
  private String m_sDefaultOrderRefID;

  @Option (names = "--swap-quantity-sign",
           paramLabel = "boolean",
           defaultValue = "true",
           description = "Swap quantity sign if needed for credit notes (default: '${DEFAULT-VALUE}')")
  private boolean m_bSwapQuantitySign;

  @Option (names = "--swap-price-sign",
           paramLabel = "boolean",
           defaultValue = "true",
           description = "Swap price sign if needed for credit notes (default: '${DEFAULT-VALUE}')")
  private boolean m_bSwapPriceSign;

  @Option (names = "--verbose",
           paramLabel = "boolean",
           defaultValue = "false",
           description = "Enable debug logging (default: '${DEFAULT-VALUE}')")
  private boolean m_bVerbose;

  @Option (names = "--disable-wildcard-expansion",
           paramLabel = "boolean",
           defaultValue = "false",
           description = "Disable wildcard expansion of filenames")
  private boolean m_bDisableWildcardExpansion;

  @Parameters (arity = "1..*", paramLabel = "source files", description = "One or more CII file(s)")
  private List <String> m_aSourceFilenames;

  private void _verboseLog (@NonNull final Supplier <String> aSupplier)
  {
    if (m_bVerbose)
      LOGGER.info (aSupplier.get ());
  }

  @NonNull
  private String _normalizeOutputDirectory (@NonNull final String sDirectory)
  {
    _verboseLog (() -> "CLI option UBL output directory '" + sDirectory + "'");
    final String ret = Paths.get (sDirectory).toAbsolutePath ().normalize ().toString ();
    if (!sDirectory.equals (ret))
      _verboseLog (() -> "Normalized UBL output directory '" + ret + "'");
    return ret;
  }

  @NonNull
  private static File _normalizeFile (@NonNull final Path aPath)
  {
    return aPath.toAbsolutePath ().normalize ().toFile ();
  }

  @NonNull
  private ICommonsList <File> _resolveWildcards (@NonNull final List <String> aFilenames) throws IOException
  {
    final ICommonsList <File> ret = new CommonsArrayList <> (aFilenames.size ());

    final File aRootDir = new File (".").getCanonicalFile ();
    for (final String sFilename : aFilenames)
    {
      if (sFilename.indexOf ('*') >= 0 ||
          sFilename.indexOf ('?') >= 0 ||
          (sFilename.indexOf ('[') >= 0 && sFilename.indexOf (']') >= 0))
      {
        // Make search pattern absolute
        final String sRealName = new File (sFilename).getAbsolutePath ();
        _verboseLog (() -> "Trying to resolve wildcards for '" + sRealName + "'");
        final PathMatcher matcher = FileSystems.getDefault ().getPathMatcher ("glob:" + sRealName);
        for (final File f : new FileSystemRecursiveIterator (aRootDir))
        {
          if (matcher.matches (f.toPath ()))
          {
            _verboseLog (() -> "  Found wildcard match '" + f + "'");
            ret.add (f);
          }
        }
      }
      else
        ret.add (new File (sFilename));
    }
    return ret;
  }

  @NonNull
  private ICommonsList <File> _normalizeInputFiles (@NonNull final List <String> aFilenames) throws IOException
  {
    final ICommonsList <File> aFiles;
    if (m_bDisableWildcardExpansion)
    {
      aFiles = new CommonsArrayList <> (aFilenames, File::new);
      _verboseLog (() -> "Using the input files '" + aFiles + "'");
    }
    else
    {
      _verboseLog (() -> "Normalizing the input files '" + aFilenames + "'");
      aFiles = _resolveWildcards (aFilenames);
      _verboseLog (() -> "Resolved wildcards of input files to '" + aFiles + "'");
    }

    final ICommonsList <File> ret = new CommonsArrayList <> ();

    for (final File aFile : aFiles)
    {
      if (aFile.isDirectory ())
      {
        _verboseLog (() -> "Input '" + aFile.toString () + "' is a Directory");
        // collecting readable and normalized absolute path files
        for (final File aChildFile : new FileSystemIterator (aFile))
        {
          final Path p = aChildFile.toPath ();
          if (Files.isReadable (p) && !Files.isDirectory (p))
          {
            ret.add (_normalizeFile (p));
            _verboseLog (() -> "Added file '" + ret.getLastOrNull ().toString () + "'");
          }
        }
      }
      else
        // Does not need to be file - only needs to be readable
        if (aFile.canRead ())
        {
          _verboseLog (() -> "Input '" + aFile.toString () + "' is a readable File");
          ret.add (_normalizeFile (aFile.toPath ()));
        }
        else
          LOGGER.warn ("Ignoring non-existing file " + aFile.getAbsolutePath ());
    }

    _verboseLog (() -> "Converting the following CII files: " + ret.getAllMapped (File::getAbsolutePath));
    return ret;
  }

  private static void _log (@NonNull final IError aError)
  {
    final String sMsg = "  " + aError.getAsString (Locale.US);
    if (aError.isError ())
      LOGGER.error (sMsg);
    else
      if (aError.isFailure ())
        LOGGER.warn (sMsg);
      else
        LOGGER.info (sMsg);
  }

  /**
   * Determine the EN 16931 edition to force, from --en-version and the deprecated --ubl alias.
   *
   * @return <code>null</code> if neither option was given, meaning the edition is detected per
   *         source file.
   */
  @Nullable
  private EEN16931Edition _determineForcedEdition ()
  {
    EEN16931Edition eFromENVersion = null;
    if (StringHelper.isNotEmpty (m_sENVersion))
    {
      eFromENVersion = EEN16931Edition.getFromIDOrNull (m_sENVersion);
      if (eFromENVersion == null)
        throw new IllegalStateException ("Unsupported EN 16931 edition '" +
                                         m_sENVersion +
                                         "' provided. Use '2017' or '2026'.");
    }

    EEN16931Edition eFromUBLVersion = null;
    if (StringHelper.isNotEmpty (m_sUBLVersion))
    {
      // Each edition prescribes exactly one UBL version, so the edition can be derived from it
      for (final EEN16931Edition e : EEN16931Edition.values ())
        if (e.getUBLSyntaxVersion ().equals (m_sUBLVersion))
        {
          eFromUBLVersion = e;
          break;
        }
      if (eFromUBLVersion == null)
        throw new IllegalStateException ("Unsupported UBL version '" +
                                         m_sUBLVersion +
                                         "' provided. Use '2.1' or '2.5', or better use --en-version.");
      LOGGER.warn ("The option --ubl is deprecated - use --en-version " + eFromUBLVersion.getID () + " instead");
    }

    if (eFromENVersion != null && eFromUBLVersion != null && eFromENVersion != eFromUBLVersion)
      throw new IllegalStateException ("The options --en-version " +
                                       m_sENVersion +
                                       " and --ubl " +
                                       m_sUBLVersion +
                                       " are inconsistent. EN 16931:2017 uses UBL 2.1 and EN 16931:2026 uses UBL 2.5.");

    return eFromENVersion != null ? eFromENVersion : eFromUBLVersion;
  }

  // doing the business
  public Integer call () throws Exception
  {
    if (m_bVerbose)
      System.setProperty ("org.slf4j.simpleLogger.defaultLogLevel", "debug");

    m_sOutputDir = _normalizeOutputDirectory (m_sOutputDir);
    final List <File> m_aSourceFiles = _normalizeInputFiles (m_aSourceFilenames);

    final EEN16931Edition eForcedEdition = _determineForcedEdition ();

    final CIIToUBLDispatcher aConverter = new CIIToUBLDispatcher ();
    aConverter.setEdition (eForcedEdition)
              .setUBLCreationMode (m_eMode)
              .setVATScheme (m_sVATScheme)
              .setCardAccountNetworkID (m_sCardAccountNetworkID)
              .setDefaultOrderRefID (m_sDefaultOrderRefID)
              .setSwapQuantitySignIfNeeded (m_bSwapQuantitySign)
              .setSwapPriceSignIfNeeded (m_bSwapPriceSign);
    // These two have no default value, and the setters reject null
    if (StringHelper.isNotEmpty (m_sCustomizationID))
      aConverter.setCustomizationID (m_sCustomizationID);
    if (StringHelper.isNotEmpty (m_sProfileID))
      aConverter.setProfileID (m_sProfileID);

    if (eForcedEdition == null)
      LOGGER.info ("Determining the EN 16931 edition per source file from BT-24");
    else
      LOGGER.info ("Using the EN 16931 edition " + eForcedEdition.getID () + " for all source files");

    for (final File f : m_aSourceFiles)
    {
      final File aDestFile = new File (m_sOutputDir, FilenameHelper.getBaseName (f) + m_sOutputFileSuffix + ".xml");

      LOGGER.info ("Converting CII file '" + f.getAbsolutePath () + "' to UBL");

      // Perform the main conversion
      final ErrorList aErrorList = new ErrorList ();
      final Serializable aUBL = aConverter.convertCIItoUBL (f, aErrorList);
      if (aErrorList.containsAtLeastOneError () || aUBL == null)
      {
        LOGGER.error ("Failed to convert CII file '" + f.getAbsolutePath () + "' to UBL:");
        for (final IError aError : aErrorList)
          _log (aError);
      }
      else
      {
        for (final IError aError : aErrorList)
          _log (aError);

        final boolean bFormattedOutput = true;
        final ESuccess eSuccess;
        if (aUBL instanceof oasis.names.specification.ubl.schema.xsd.invoice_21.InvoiceType)
        {
          eSuccess = UBL21Marshaller.invoice ()
                                    .setFormattedOutput (bFormattedOutput)
                                    .write ((oasis.names.specification.ubl.schema.xsd.invoice_21.InvoiceType) aUBL,
                                            aDestFile);
        }
        else
          if (aUBL instanceof oasis.names.specification.ubl.schema.xsd.creditnote_21.CreditNoteType)
          {
            eSuccess = UBL21Marshaller.creditNote ()
                                      .setFormattedOutput (bFormattedOutput)
                                      .write ((oasis.names.specification.ubl.schema.xsd.creditnote_21.CreditNoteType) aUBL,
                                              aDestFile);
          }
          else
            if (aUBL instanceof oasis.names.specification.ubl.schema.xsd.invoice_25.InvoiceType)
            {
              eSuccess = UBL25Marshaller.invoice ()
                                        .setFormattedOutput (bFormattedOutput)
                                        .write ((oasis.names.specification.ubl.schema.xsd.invoice_25.InvoiceType) aUBL,
                                                aDestFile);
            }
            else
              if (aUBL instanceof oasis.names.specification.ubl.schema.xsd.creditnote_25.CreditNoteType)
              {
                eSuccess = UBL25Marshaller.creditNote ()
                                          .setFormattedOutput (bFormattedOutput)
                                          .write ((oasis.names.specification.ubl.schema.xsd.creditnote_25.CreditNoteType) aUBL,
                                                  aDestFile);
              }
              else
                throw new IllegalStateException ("Unsupported UBL document type " + aUBL.getClass ().getName ());

        if (eSuccess.isSuccess ())
          LOGGER.info ("Successfully wrote UBL file '" + aDestFile.getAbsolutePath () + "'");
        else
          LOGGER.error ("Failed to write UBL file '" + aDestFile.getAbsolutePath () + "'");
      }
    }

    return Integer.valueOf (0);
  }

  public static void main (final String [] aArgs)
  {
    LOGGER.info ("CII to UBL Converter v" +
                 CEn16931Cii2UblVersion.BUILD_VERSION +
                 " (build " +
                 CEn16931Cii2UblVersion.BUILD_TIMESTAMP +
                 ")");

    final CommandLine cmd = new CommandLine (new CIIToUBLConverter ());
    cmd.setCaseInsensitiveEnumValuesAllowed (true);
    final int nExitCode = cmd.execute (aArgs);
    System.exit (nExitCode);
  }
}
