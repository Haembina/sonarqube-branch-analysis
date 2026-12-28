/*
 * SonarQube
 * Copyright (C) 2009-2025 SonarSource SA
 * mailto:info AT sonarsource DOT com
 * Copyright (C) 2026 Haembina
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301, USA.
 */

import { isStringDefined } from '~shared/helpers/types';
import { AlmIconKey } from '~shared/types/onboarding';
import { almKeyToIconKey } from '~sq-server-commons/helpers/almIcons';
import { AlmKeys } from '~sq-server-commons/types/alm-settings';

const ICON_KEYS: AlmIconKey[] = ['azure', 'bitbucket', 'github', 'gitlab'];

export function platformIconKey(almKey?: string): AlmIconKey | undefined {
  return ICON_KEYS.find((key) => isStringDefined(almKey) && key === almKeyToIconKey(almKey as AlmKeys));
}

export function pullRequestPlatform(url = ''): AlmKeys | undefined {
  const lowerCaseUrl = url.toLowerCase();

  if (lowerCaseUrl.includes(AlmKeys.GitHub)) {
    return AlmKeys.GitHub;
  } else if (lowerCaseUrl.includes(AlmKeys.GitLab)) {
    return AlmKeys.GitLab;
  } else if (lowerCaseUrl.includes(AlmKeys.BitbucketServer)) {
    return AlmKeys.BitbucketServer;
  } else if (
    lowerCaseUrl.includes(AlmKeys.Azure) ||
    lowerCaseUrl.includes('microsoft') ||
    lowerCaseUrl.includes('visualstudio')
  ) {
    return AlmKeys.Azure;
  }

  return undefined;
}
