/**
 * Moteur de synchronisation hors ligne.
 * Prepare le coffre local par utilisateur, chiffre les commandes dans IndexedDB, les envoie par lots a /synchro/lots avec idempotence,
 * gere les conflits, les echecs et les reessais progressifs.
 * Proprietes / signaux utilises : `api`, `auth`, `network`, `utilisateurActif`, `pret`, `file`, `erreur`.
 */

import { Injectable, computed, effect, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ApiClient } from '../http/api';
import { CategorieDto, ErreurApi, OperationSynchro, ResultatSynchro, UtilisateurDto } from '../../shared/models/dto';
import { AuthStore } from '../auth/auth.store';
import { uuidv7 } from '../i18n/format';
import { isUnlocked, lock, open, seal, unlock } from './crypto';
import { FilePendingRecord, OperationLocaleRecord, openLocalDb } from './local-db';
import { ElementFileAttente, CommandeHorsLigne, ConflitHorsLigne } from './offline.models';
import { batchSyncItems, retryDelayMs } from './sync-policy';
import { NetworkService } from './network.service';

interface CleCoffre {
  sel: Uint8Array;
  cleEnveloppee: ArrayBuffer;
}

interface ReponseLot {
  resultats: ResultatSynchro[];
}

@Injectable({ providedIn: 'root' })
export class SyncEngine {
  private readonly api = inject(ApiClient);
  private readonly auth = inject(AuthStore);
  private readonly network = inject(NetworkService);
  private readonly utilisateurActif = signal<string | null>(null);
  private synchronisationEnCours = false;
  private temporisateur: ReturnType<typeof setTimeout> | null = null;

  readonly pret = computed(() => this.utilisateurActif() !== null && isUnlocked());
  readonly file = signal<ElementFileAttente[]>([]);
  readonly erreur = signal('');

  constructor() {
    // Effet reactif : verrouille/reinitialise la file a la deconnexion, et lance une synchro automatique
    // des que l'utilisatrice est connectee, le reseau disponible et le coffre local deverrouille.
    effect(() => {
      if (!this.auth.utilisateur()) {
        this.utilisateurActif.set(null);
        this.file.set([]);
        if (this.temporisateur) clearTimeout(this.temporisateur);
        this.temporisateur = null;
        return;
      }
      if (this.network.online() && this.pret() && !this.auth.modeHorsLigne()) {
        void this.synchroniser();
      }
    });
  }

  // Prepare le coffre local de l'utilisateur : deverrouille la cle existante ou en cree une (sel 16 octets + DEK enveloppee).
  // Refuse d'ecraser une cle absente si des donnees locales existent deja (protection anti-perte de donnees).
  async preparer(utilisateurId: string, motDePasse: string): Promise<void> {
    if (!utilisateurId || !motDePasse) {
      throw new Error('L’utilisateur et le mot de passe sont nécessaires pour protéger les données hors ligne.');
    }
    lock();
    this.utilisateurActif.set(null);
    this.file.set([]);
    const db = await openLocalDb(utilisateurId);
    const valeurCle = await db.get('meta', 'cle-hors-ligne');
    const cleExistante = this.lireCleCoffre(valeurCle);
    if (valeurCle !== undefined && cleExistante === null) {
      throw new Error('La clé de chiffrement locale est illisible; les données hors ligne ont été conservées.');
    }
    if (cleExistante) {
      // Coffre existant : le mot de passe depenveloppe la DEK sans modifier les donnees stockees.
      await unlock(motDePasse, cleExistante.sel, cleExistante.cleEnveloppee);
    } else {
      const aDesDonnees = (await db.getAll('operations')).length > 0
        || (await db.getAll('filePending')).length > 0
        || (await db.get('meta', 'session-hors-ligne')) !== undefined;
      if (aDesDonnees) {
        throw new Error('La clé locale est absente; les données hors ligne ont été conservées sans être remplacées.');
      }
      const sel = crypto.getRandomValues(new Uint8Array(16));
      const cleEnveloppee = await unlock(motDePasse, sel);
      await db.put('meta', { sel, cleEnveloppee } satisfies CleCoffre, 'cle-hors-ligne');
    }
    this.utilisateurActif.set(utilisateurId);
    this.erreur.set('');
    await this.actualiserFile();
  }

  // Memorise le profil minimal chiffre pour permettre une reconnexion hors ligne ulterieure.
  async memoriserSessionHorsLigne(utilisateur: UtilisateurDto): Promise<void> {
    const db = await this.baseLocale();
    const profilLocal = utilisateur;
    const chiffree = await seal(profilLocal);
    await db.put('meta', chiffree, 'session-hors-ligne');
    if (typeof localStorage !== 'undefined') localStorage.setItem('noodo-dernier-utilisateur', utilisateur.id);
  }

  // Restaure la session hors ligne du dernier utilisateur prepare sur l'appareil apres verification du mot de passe local.
  async restaurerSessionHorsLigne(motDePasse: string): Promise<UtilisateurDto> {
    lock();
    this.utilisateurActif.set(null);
    this.file.set([]);
    const utilisateurId = typeof localStorage !== 'undefined' ? localStorage.getItem('noodo-dernier-utilisateur') : null;
    if (!utilisateurId) {
      throw new Error('Aucun compte NOODO n’a encore été préparé sur cet appareil.');
    }
    const db = await openLocalDb(utilisateurId);
    const cleExistante = this.lireCleCoffre(await db.get('meta', 'cle-hors-ligne'));
    if (!cleExistante) {
      throw new Error('Le stockage local protégé est indisponible sur cet appareil.');
    }
    await unlock(motDePasse, cleExistante.sel, cleExistante.cleEnveloppee);
    const profilChiffre = await db.get('meta', 'session-hors-ligne');
    if (!this.estChargeChiffree(profilChiffre)) {
      throw new Error('Le profil local est illisible; aucune donnée enregistrée n’a été supprimée.');
    }
    const utilisateur = await open<UtilisateurDto>(profilChiffre);
    if (!utilisateur.id || utilisateur.id !== utilisateurId || !utilisateur.compteId) {
      throw new Error('Le profil local ne correspond pas à l’utilisateur préparé.');
    }
    this.utilisateurActif.set(utilisateurId);
    this.erreur.set('');
    await this.actualiserFile();
    return utilisateur;
  }

  async chargerCategories(): Promise<CategorieDto[] | null> {
    const db = await this.baseLocale();
    const stockees = await db.get('referentiels', 'categories');
    if (!stockees) return null;
    return open<CategorieDto[]>(stockees);
  }

  async memoriserCategories(categories: CategorieDto[]): Promise<void> {
    const db = await this.baseLocale();
    const chiffrees = await seal(categories);
    await db.put('referentiels', chiffrees, 'categories');
  }

  // Ajoute une creation/correction chiffree dans IndexedDB (transaction atomique operations + filePending) puis declenche la synchro si en ligne.
  async mettreEnFile(commande: CommandeHorsLigne): Promise<void> {
    const db = await this.baseLocale();
    const id = commande.type === 'OPERATION' ? commande.charge.id : commande.charge.nouvelleId;
    const dateOperation = commande.charge.dateOperation;
    const chiffree = await seal(commande);
    const maintenant = Date.now();
    const locale: OperationLocaleRecord = {
      id,
      ...chiffree,
      etat: 'EN_ATTENTE',
      dateOperation,
    };
    const enAttente: FilePendingRecord = {
      id,
      type: commande.type,
      ...chiffree,
      essais: 0,
      prochainEssai: maintenant,
      creeLe: maintenant,
      etat: 'EN_ATTENTE',
    };
    const tx = db.transaction(['operations', 'filePending'], 'readwrite');
    await Promise.all([tx.objectStore('operations').put(locale), tx.objectStore('filePending').put(enAttente)]);
    await tx.done;
    await this.actualiserFile();
    if (this.network.online()) void this.synchroniser();
  }

  async actualiserFile(): Promise<void> {
    const db = await this.baseLocale();
    const records = await db.getAll('filePending');
    const elements = await Promise.all(records.map(async (record) => {
      const contenu: unknown = await open(record);
      if (record.etat === 'CONFLIT') {
        if (!this.estConflit(contenu)) {
          throw new Error(`Le conflit local ${record.id} est illisible.`);
        }
        return {
          id: record.id,
          type: record.type,
          commande: contenu.commande,
          serveur: contenu.serveur,
          etat: record.etat,
          essais: record.essais,
          code: record.code,
        } satisfies ElementFileAttente;
      }
      if (!this.estCommande(contenu)) {
        throw new Error(`L’opération locale ${record.id} est illisible.`);
      }
      return {
        id: record.id,
        type: record.type,
        commande: contenu,
        etat: record.etat,
        essais: record.essais,
        code: record.code,
      } satisfies ElementFileAttente;
    }));
    this.file.set(elements.sort((a, b) => a.id.localeCompare(b.id)));
  }

  // Boucle de synchronisation : envoie un lot a la fois vers POST /synchro/lots avec la cle d'idempotence du lot.
  // Les elements d'un lot en cours conservent la meme lotCle tant que l'accuse n'est pas recu, permettant un rejeu sans doublon serveur.
  async synchroniser(): Promise<void> {
    if (this.synchronisationEnCours || !this.network.online() || !this.pret() || this.auth.modeHorsLigne()) return;
    this.synchronisationEnCours = true;
    this.erreur.set('');
    if (this.temporisateur) clearTimeout(this.temporisateur);
    this.temporisateur = null;
    try {
      const db = await this.baseLocale();
      while (this.network.online()) {
        const maintenant = Date.now();
        const attente = (await db.getAll('filePending'))
          .filter((record) => record.etat === 'EN_ATTENTE')
          .sort((a, b) => a.prochainEssai - b.prochainEssai);
        const enCours = attente.filter((record) => record.lotCle);
        const cleExistante = enCours[0]?.lotCle;
        const lotEnCours = cleExistante ? enCours.filter((record) => record.lotCle === cleExistante) : [];
        let candidats: FilePendingRecord[];
        if (cleExistante) {
          candidats = lotEnCours.every((record) => record.prochainEssai <= maintenant) ? lotEnCours : [];
        } else {
          candidats = attente.filter((record) => record.prochainEssai <= maintenant);
        }
        if (candidats.length === 0) {
          this.programmerNouvelEssai(attente);
          break;
        }
        // Regroupe les candidats en lot de 50 max ; la cle de lot est persistee avant l'envoi pour garantir l'idempotence en cas de coupure.
        const lot = batchSyncItems(candidats)[0];
        const cleLot = cleExistante ?? uuidv7();
        const stabilises = await Promise.all(lot.map(async (record) => {
          const fixe = { ...record, lotCle: cleLot };
          await db.put('filePending', fixe);
          return fixe;
        }));
        const commandes = await Promise.all(stabilises.map((record) => open<CommandeHorsLigne>(record)));
        const payload: { operations: OperationSynchro[] } = {
          operations: commandes.map((commande) => ({
            type: commande.type,
            charge: { ...commande.charge },
            cibleId: commande.type === 'CORRECTION' ? commande.cibleId : undefined,
            versionBase: commande.type === 'CORRECTION' ? commande.versionBase : undefined,
          })),
        };
        let reponse: ReponseLot;
        try {
          reponse = await firstValueFrom(this.api.post<ReponseLot>('/synchro/lots', payload, cleLot));
        } catch (cause) {
          await this.gererEchec(db, stabilises, cause);
          await this.actualiserFile();
          break;
        }
        if (!reponse?.resultats || reponse.resultats.length !== stabilises.length) {
          const cause = new Error('Le serveur a renvoyé un accusé de synchronisation incomplet.');
          await this.gererEchec(db, stabilises, cause);
          await this.actualiserFile();
          break;
        }
        // Traite chaque accuse individuallement : CREEE/DEJA_PRESENTE supprime de la file, CONFLIT stocke les deux versions, sinon ERREUR.
        for (const [index, record] of stabilises.entries()) {
          await this.traiterResultat(db, record, commandes[index], reponse.resultats[index]);
        }
        await this.actualiserFile();
      }
    } catch (cause) {
      this.erreur.set(this.message(cause));
    } finally {
      this.synchronisationEnCours = false;
    }
  }

  // Relance manuelle d'un element en erreur definitive (remet prochainEssai a maintenant et efface l'ancienne cle de lot).
  async reessayer(id: string): Promise<void> {
    const db = await this.baseLocale();
    const record = await db.get('filePending', id);
    if (!record || record.etat !== 'ERREUR') return;
    await db.put('filePending', { ...record, etat: 'EN_ATTENTE', code: undefined, prochainEssai: Date.now(), lotCle: undefined });
    const locale = await db.get('operations', id);
    if (locale) await db.put('operations', { ...locale, etat: 'EN_ATTENTE' });
    await this.actualiserFile();
    if (this.network.online()) void this.synchroniser();
  }

  // Resolution d'un conflit : SERVEUR remplace l'original local par la version serveur, LOCAL cree une nouvelle correction
  // basee sur la version serveur courante (interdit aux employes si l'operation n'est pas la leur ou serveur annule).
  async resoudreConflit(id: string, choix: 'SERVEUR' | 'LOCAL'): Promise<void> {
    const db = await this.baseLocale();
    const record = await db.get('filePending', id);
    if (!record || record.etat !== 'CONFLIT') {
      throw new Error('Ce conflit n’est plus disponible.');
    }
    const contenu: unknown = await open(record);
    if (!this.estConflit(contenu)) {
      throw new Error(`Le conflit local ${id} est illisible.`);
    }
    const conflit = contenu;
    if (choix === 'SERVEUR') {
      const chiffree = await seal(conflit.serveur);
      const locale = await db.get('operations', id);
      if (locale) await db.put('operations', { ...locale, ...chiffree, etat: 'SYNCHRONISEE' });
      await db.delete('filePending', id);
    } else {
      if (conflit.serveur.statut !== 'CONFIRMEE') {
        throw new Error('La version serveur est annulée. Elle doit être réexaminée avant de choisir la version locale.');
      }
      const utilisateur = this.auth.utilisateur();
      if (utilisateur?.role === 'EMPLOYE' && conflit.serveur.saisiPar !== utilisateur.id) {
        throw new Error('Cet accès ne peut pas corriger cette opération; demandez à la propriétaire de réexaminer le conflit.');
      }
      const chargeLocale = conflit.commande.charge;
      const charge = {
        type: chargeLocale.type,
        destination: chargeLocale.destination,
        montant: chargeLocale.montant,
        categorieId: chargeLocale.categorieId,
        moyen: chargeLocale.moyen,
        dateOperation: chargeLocale.dateOperation,
        libelle: chargeLocale.libelle,
        motif: conflit.commande.type === 'CORRECTION' ? conflit.commande.charge.motif : 'Version locale choisie après conflit hors ligne',
        nouvelleId: uuidv7(),
      };
      const commande: CommandeHorsLigne = {
        type: 'CORRECTION',
        cibleId: conflit.serveur.id,
        versionBase: conflit.serveur.version,
        charge,
      };
      const chiffree = await seal(commande);
      await db.put('filePending', {
        ...record,
        type: 'CORRECTION',
        ...chiffree,
        essais: 0,
        prochainEssai: Date.now(),
        lotCle: undefined,
        etat: 'EN_ATTENTE',
        code: undefined,
      });
      const locale = await db.get('operations', id);
      if (locale) await db.put('operations', { ...locale, ...chiffree, etat: 'EN_ATTENTE' });
    }
    await this.actualiserFile();
    if (this.network.online()) void this.synchroniser();
  }

  private async traiterResultat(
    db: Awaited<ReturnType<typeof openLocalDb>>,
    record: FilePendingRecord,
    commande: CommandeHorsLigne,
    resultat: ResultatSynchro,
  ): Promise<void> {
    const locale = await db.get('operations', record.id);
    if (resultat.resultat === 'CREEE' || resultat.resultat === 'DEJA_PRESENTE') {
      if (locale) {
        const chiffree = await seal(resultat.serveur ?? commande);
        await db.put('operations', { ...locale, ...chiffree, etat: 'SYNCHRONISEE' });
      }
      await db.delete('filePending', record.id);
      return;
    }
    if (resultat.resultat === 'CONFLIT') {
      if (!resultat.serveur) throw new Error(`Le serveur n’a pas fourni la version en conflit pour ${record.id}.`);
      const conflit: ConflitHorsLigne = { commande, serveur: resultat.serveur };
      const chiffree = await seal(conflit);
      await db.put('filePending', { ...record, ...chiffree, etat: 'CONFLIT', lotCle: undefined });
      if (locale) await db.put('operations', { ...locale, etat: 'CONFLIT' });
      return;
    }
    await db.put('filePending', {
      ...record,
      etat: 'ERREUR',
      code: resultat.code ?? 'SYNCHRO_REFUSEE',
      lotCle: undefined,
    });
    if (locale) await db.put('operations', { ...locale, etat: 'ERREUR' });
  }

  // Gestion d'un echec reseau/serveur : 401 = arret sans retry, erreurs transitoires (0, 408, 429, 5xx) = reessai progressif,
  // autres 4xx = statut ERREUR definitif necessitant une intervention.
  private async gererEchec(
    db: Awaited<ReturnType<typeof openLocalDb>>,
    records: FilePendingRecord[],
    cause: unknown,
  ): Promise<void> {
    const erreurApi = this.erreurApi(cause);
    this.erreur.set(erreurApi?.message ?? this.message(cause));
    if (erreurApi?.statut === 401) return;
    const peutRetenter = !erreurApi || erreurApi.statut === 0 || erreurApi.statut === 408
      || erreurApi.statut === 429 || erreurApi.statut >= 500;
    for (const record of records) {
      if (peutRetenter) {
        const essais = record.essais + 1;
        await db.put('filePending', {
          ...record,
          essais,
          code: erreurApi?.code ?? 'RESEAU_INDISPONIBLE',
          prochainEssai: Date.now() + retryDelayMs(essais),
        });
      } else {
        await db.put('filePending', {
          ...record,
          etat: 'ERREUR',
          code: erreurApi?.code ?? 'ERREUR_SYNC',
          lotCle: undefined,
        });
        const locale = await db.get('operations', record.id);
        if (locale) await db.put('operations', { ...locale, etat: 'ERREUR' });
      }
    }
    if (peutRetenter) {
      this.temporisateur = setTimeout(() => void this.synchroniser(), retryDelayMs(records[0].essais + 1));
    }
  }

  // Programme un setTimeout sur l'element EN_ATTENTE dont le prochainEssai est le plus proche.
  private programmerNouvelEssai(records: FilePendingRecord[]): void {
    const prochaine = records
      .filter((record) => record.etat === 'EN_ATTENTE')
      .reduce<number | null>((earliest, record) => earliest === null
        ? record.prochainEssai
        : Math.min(earliest, record.prochainEssai), null);
    if (prochaine === null) return;
    if (this.temporisateur) clearTimeout(this.temporisateur);
    this.temporisateur = setTimeout(() => void this.synchroniser(), Math.max(0, prochaine - Date.now()));
  }

  // Garde-fou : toute lecture/ecriture IndexedDB exige une utilisatrice active et un coffre deverrouille.
  private async baseLocale(): Promise<Awaited<ReturnType<typeof openLocalDb>>> {
    const utilisateurId = this.utilisateurActif();
    if (!utilisateurId || !this.pret()) {
      throw new Error('Déverrouillez le stockage local avec votre mot de passe pour accéder aux données hors ligne.');
    }
    return openLocalDb(utilisateurId);
  }

  private lireCleCoffre(value: unknown): CleCoffre | null {
    if (value === undefined) {
      return null;
    }
    if (typeof value !== 'object' || value === null || !('sel' in value) || !('cleEnveloppee' in value)) {
      throw new Error('La clé de chiffrement locale est illisible; les données hors ligne ont été conservées.');
    }
    const sel = value.sel;
    const cleEnveloppee = value.cleEnveloppee;
    if (sel instanceof Uint8Array && this.estArrayBuffer(cleEnveloppee)) {
      return { sel, cleEnveloppee };
    }
    throw new Error('La clé de chiffrement locale est illisible; les données hors ligne ont été conservées.');
  }

  private estChargeChiffree(value: unknown): value is { payload: ArrayBuffer; iv: Uint8Array } {
    return typeof value === 'object' && value !== null
      && 'payload' in value && this.estArrayBuffer(value.payload)
      && 'iv' in value && value.iv instanceof Uint8Array;
  }

  private estArrayBuffer(value: unknown): value is ArrayBuffer {
    return value instanceof ArrayBuffer || Object.prototype.toString.call(value) === '[object ArrayBuffer]';
  }

  private estCommande(value: unknown): value is CommandeHorsLigne {
    if (typeof value !== 'object' || value === null || !('type' in value) || !('charge' in value)) return false;
    const commande = value as Partial<CommandeHorsLigne>;
    if (commande.type === 'OPERATION') return Boolean(commande.charge && 'id' in commande.charge);
    return commande.type === 'CORRECTION' && Boolean(commande.cibleId && commande.versionBase && commande.charge);
  }

  private estConflit(value: unknown): value is ConflitHorsLigne {
    if (typeof value !== 'object' || value === null || !('commande' in value) || !('serveur' in value)) return false;
    const conflit = value as Partial<ConflitHorsLigne>;
    return this.estCommande(conflit.commande) && Boolean(conflit.serveur && conflit.serveur.id);
  }

  private erreurApi(cause: unknown): ErreurApi | null {
    if (typeof cause !== 'object' || cause === null || !('statut' in cause) || typeof cause.statut !== 'number') {
      return null;
    }
    return cause as ErreurApi;
  }

  private message(cause: unknown): string {
    return cause instanceof Error ? cause.message : 'La synchronisation locale a échoué.';
  }
}
