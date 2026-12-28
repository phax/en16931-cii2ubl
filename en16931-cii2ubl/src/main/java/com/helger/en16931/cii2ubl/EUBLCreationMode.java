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
package com.helger.en16931.cii2ubl;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.base.id.IHasID;
import com.helger.base.lang.EnumHelper;

/**
 * UBL file type creation mode.
 *
 * @author Philip Helger
 * @since 1.1.5
 */
public enum EUBLCreationMode implements IHasID <String>
{
  /** Automatic determination */
  AUTOMATIC ("automatic"),
  /** Force to use Invoice */
  INVOICE ("invoice"),
  /** Force to use CreditNote */
  CREDIT_NOTE ("credit_note");

  private final String m_sID;

  EUBLCreationMode (@NonNull @Nonempty final String sID)
  {
    m_sID = sID;
  }

  /**
   * @return The stable ID of this mode, as used e.g. on the command line. Neither
   *         <code>null</code> nor empty.
   * @since 4.0.4
   */
  @NonNull
  @Nonempty
  public String getID ()
  {
    return m_sID;
  }

  /**
   * Find the creation mode with the provided ID, ignoring the case.
   *
   * @param sID
   *        The ID to search. May be <code>null</code>.
   * @return <code>null</code> if no such creation mode exists.
   * @since 4.0.4
   */
  @Nullable
  public static EUBLCreationMode getFromIDCaseInsensitiveOrNull (@Nullable final String sID)
  {
    return EnumHelper.getFromIDCaseInsensitiveOrNull (EUBLCreationMode.class, sID);
  }
}
